package __PACKAGE__

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mascota Nova: Nova con cuerpo. Una burbuja de gelatina azul, translúcida, con su anillo de planeta, sus ojos
 * sonrientes, burbujas y luces alrededor (de la imagen que hizo Anderson).
 *
 * (8.4 beta 12) Ahora en 3D de verdad: se dibuja en vivo con un shader (AGSL, Android 13 o más) que la «ve» con volumen
 * —la luz entra en la gelatina, se dobla y se oscurece cuanto más gelatina cruza, como el agua—, con su borde de luz
 * cian y violeta, capas de luz por dentro, el anillo con su estela, burbujas que la rodean, puntos de luz y su reflejo en
 * el suelo. Gira un poco, saluda con un bracito de vez en cuando, baila con los dos al golpe de lo que suena, habla,
 * piensa y se duerme. Si se quiere (Ajustes › Detalles › «Mascota del color de la portada»), toma el color de la portada
 * de lo que suena. En móviles más viejos o con «animaciones ligeras», una versión sencilla con formas.
 */
internal object Mascota {
    /** (lee [Ver.n] para que lo que la enseña se rehaga al encenderla o apagarla en Ajustes) */
    fun on(): Boolean { @Suppress("UNUSED_VARIABLE") val v = Ver.n; return Prefs.bool("mascota", true) }
    /** Si toma el color de la portada de lo que suena (apagado al principio: azul, como la imagen). */
    fun colorOn(): Boolean = Prefs.bool("mascotaColor", false)
    // (para las pruebas y el diagnóstico)
    @Volatile var shaderErr = ""; @Volatile var conShader = false; @Volatile var fotogramas = 0L; @Volatile var ultModo = ""; @Volatile var golpes = 0; @Volatile var carga = 0f
    @Volatile var tono = 0f; @Volatile var satur = 1f; @Volatile var paleta = false; @Volatile var tonoObj = 0f; @Volatile var saturObj = 1f
    private var actividad = SystemClock.uptimeMillis()
    @Volatile var forzado = ""   // (pruebas: un modo fijo)

    /** Qué hace ahora: "habla" · "piensa" · "baila" · "duerme" · "feliz". */
    fun modo(now: Long): String {
        if (forzado.isNotEmpty()) return forzado
        val habla = Voz.speaking
        val piensa = Remix.busy || LetraNova.estado == "escuchando" || Actuacion.estado == "mezclando"
        val suena = Bar.playing || Karaoke.sonando
        if (habla || piensa || suena) actividad = now
        return when { habla -> "habla"; piensa -> "piensa"; suena -> "baila"; now - actividad > 60_000 -> "duerme"; else -> "feliz" }
    }

    // el golpe de lo que suena (los graves del espectro: cuando suben de golpe por encima de su media)
    private var media = 0.2f; private var golpeAt = 0L; private var oido = 0L; private var bpmDe = ""; private var bpm = 110.0
    fun golpe(now: Long, baila: Boolean): Float {
        if (!baila) return 0f
        Espectro.use()
        val sp = Espectro.now()
        if (sp != null && sp.size >= 8) {
            var s = 0f; for (i in 1..4) s += (sp[i].toInt() and 255) / 255f
            val b = s / 4f
            if (b > media * 1.3f && b > 0.3f && now - golpeAt > 260) { golpeAt = now; oido = now; golpes++ }
            media += (b - media) * 0.06f
        }
        if (now - oido > 2000) {
            // (sin espectro, o si los graves no marcan el golpe: al ritmo de la canción, si Nova lo sabe; si no, a 110 por minuto)
            val t = Player.current()
            if ((t?.id ?: "") != bpmDe) { bpmDe = t?.id ?: ""; bpm = Analizador.get(t)?.takeIf { it.conf >= 1.5 && it.bpm in 60.0..200.0 }?.bpm ?: 110.0 }
            val per = (60_000.0 / bpm).toLong()
            if (now - golpeAt > per) { golpeAt = now - (now - golpeAt) % per; golpes++ }
        }
        val dt = (now - golpeAt).toFloat()
        return exp(-dt / 110f) * (1f - exp(-dt / 12f))
    }

    // el color de la portada: cuánto girar el tono (en radianes, desde el azul de Nova) y cuánto color dejar
    private const val TONO_NOVA = 226f
    private var colorVisto = 0L; private var colorSi = false
    /** [giro del tono, saturación] a los que tiene que ir ahora (sin la opción, o sin portada con color: el azul de siempre). */
    fun colorObjetivo(now: Long): FloatArray {
        if (now - colorVisto > 1000) { colorVisto = now; colorSi = colorOn() }
        if (!colorSi) { paleta = false; tonoObj = 0f; saturObj = 1f; return floatArrayOf(0f, 1f) }
        val id = Player.current()?.id
        val pal = if (id != null) VizCtl.coverPal(id) else null
        val c = pal?.firstOrNull()
        paleta = c != null
        if (c == null) { tonoObj = 0f; saturObj = 1f; return floatArrayOf(0f, 1f) }
        val r = c[0]; val g = c[1]; val b = c[2]
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = mx - mn
        var h = 0f
        if (d > 1e-4f) { h = when (mx) { r -> ((g - b) / d) % 6f; g -> (b - r) / d + 2f; else -> (r - g) / d + 4f } * 60f; if (h < 0f) h += 360f }
        val s = if (mx > 0f) d / mx else 0f
        var giro = (h - TONO_NOVA) * (PI.toFloat() / 180f)
        while (giro > PI) giro -= (2 * PI).toFloat(); while (giro < -PI) giro += (2 * PI).toFloat()
        tonoObj = giro; saturObj = if (s < 0.22f) 0.3f else 1f
        return floatArrayOf(tonoObj, saturObj)
    }

    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "mascota" -> Ajustes.set("mascota", o.optBoolean("on", true))
            "mascotaColor" -> Ajustes.set("mascotaColor", o.optBoolean("on", false))
            "mascotaModo" -> forzado = o.optString("m", "")
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject = JSONObject().put("on", on()).put("shader", conShader).put("err", shaderErr).put("fotogramas", fotogramas).put("modo", ultModo).put("golpes", golpes).put("carga", Math.round(carga))
        .put("color", colorOn()).put("tono", Math.round(tono * 1000) / 1000.0).put("satur", Math.round(satur * 1000) / 1000.0).put("paleta", paleta).put("tonoObj", Math.round(tonoObj * 1000) / 1000.0).put("saturObj", saturObj.toDouble()).put("v", 3)
        .put("conPortada", JSONArray(try { synchronized(Lib) { Lib.tracks.filter { !it.demo && !it.net && Lib.coverFile(it) != null }.take(4).map { it.id } } } catch (t: Throwable) { emptyList<String>() }))

    /** Nova en 3D (de la vista previa de la mascota, el mismo dibujo; fondo transparente). */
    const val AGSL = """
uniform float2 res;uniform float t;uniform float beat;uniform float talk;uniform float blink;uniform float think;uniform float sleep;uniform float energy;uniform float hue;uniform float sat;
float sq(float x){return x*x;}
float h1(float n){return fract(sin(n*127.1)*43758.5453);}
float2x2 r2(float a){float c=cos(a),s=sin(a);return float2x2(c,-s,s,c);}
float smin(float a,float b,float k){float h=clamp(0.5+0.5*(b-a)/k,0.0,1.0);return mix(b,a,h)-k*h*(1.0-h);}
float capsule(float3 p,float3 a,float3 b,float ibb){float3 pa=p-a,ba=b-a;float h=clamp(dot(pa,ba)*ibb,0.0,1.0);return length(pa-ba*h)-mix(0.135,0.105,h);}
// (lo calcula la app una vez por fotograma: el giro y el aplastón del cuerpo, los brazos, dónde están los puntos de luz, las burbujas y las chispas)
uniform float gBob;uniform float gWob;uniform float gPx;uniform float rph;
uniform float4 rot;uniform float2 isq;
uniform float3 aL;uniform float3 tL;uniform float3 aR;uniform float3 tR;uniform float2 ib;
uniform float4 dots[16];uniform float4 bub[4];uniform float4 spk[22];uniform float spz[22];
float3 toLocal(float3 p){
  p.y=(p.y-gBob)*isq.y; p.xz*=isq.x;
  p.xz=float2(rot.x*p.x+rot.y*p.z,-rot.y*p.x+rot.x*p.z);
  p.xy=float2(rot.z*p.x+rot.w*p.y,-rot.w*p.x+rot.z*p.y);
  return p;
}
float body(float3 q){
  float3 s=q/float3(1.0,0.96,0.86);
  float d=length(s)-1.0;
  float3 l1=s-float3(-0.12,0.95,0.06); float3 l2=s-float3(0.45,0.78,0.0); float3 l3=s-float3(0.95,-0.15,0.05); float3 l4=s-float3(-0.92,0.38,0.08);
  float3 l5=s-float3(0.5,-0.8,0.15); float3 c1=s-float3(0.76,0.55,0.05); float3 c2=s-float3(-0.7,-0.66,0.1); float3 c3=s-float3(-0.62,0.78,0.05); float3 c4=s-float3(-0.15,-0.98,0.1);
  d-=0.2*exp(-dot(l1,l1)*4.5)+0.07*exp(-dot(l2,l2)*7.0)+0.09*exp(-dot(l3,l3)*5.5)+0.09*exp(-dot(l4,l4)*6.5)+0.06*exp(-dot(l5,l5)*6.0);
  d+=0.07*exp(-dot(c1,c1)*9.0)+0.04*exp(-dot(c2,c2)*8.0)+0.07*exp(-dot(c3,c3)*12.0)+0.04*exp(-dot(c4,c4)*7.0);
  d-=gWob*sin(3.1*s.x+t*1.1)*sin(2.7*s.y+t*1.3+1.0)*sin(2.3*s.z+t*0.8);
  return d*0.85;
}
float sdf(float3 q){
  float d=body(q);
  d=smin(d,capsule(q,aL,tL,ib.x),0.13);
  d=smin(d,capsule(q,aR,tR,ib.y),0.13);
  return d;
}
float3 nrm(float3 q){float2 e=float2(0.004,-0.004);
  return normalize(e.xyy*sdf(q+e.xyy)+e.yyx*sdf(q+e.yyx)+e.yxy*sdf(q+e.yxy)+e.xxx*sdf(q+e.xxx));}
float sdMoon(float2 p,float d,float ra,float rb){
  p.y=abs(p.y);
  float a=(ra*ra-rb*rb+d*d)/(2.0*d); float b=sqrt(max(ra*ra-a*a,0.0));
  if(d*(p.x*b-p.y*a)>d*d*max(b-p.y,0.0)) return length(p-float2(a,b));
  return max(length(p)-ra,-(length(p-float2(d,0.0))-rb));
}
// la cara (en el plano de delante del cuerpo)
float4 face(float2 f){
  float3 c=float3(0.0); float a=0.0;
  float2 g=f-float2(think*0.05,think*0.06);
  for(int s=0;s<2;s++){
    float sx=s==0?-1.0:1.0;
    float2 e=g-float2(sx*0.42,0.14);
    float bl=clamp(blink,0.0,1.0);
    e.y/=max(0.1,1.0-bl*0.9);
    float2 pe=e-float2(0.0,-0.03); float happy=sdMoon(float2(-pe.y,pe.x),0.12,0.19,0.225);
    float dotE=length(e*float2(1.0,0.85))-0.085;
    float sl=max(abs(length(e-float2(0.0,0.10))-0.15)-0.022,e.y-0.0);
    float de=mix(mix(happy,dotE,think),sl,sleep);
    float m=1.0-smoothstep(-0.006,0.006,de);
    float3 ec=mix(float3(0.7,1.0,1.0),float3(0.25,0.85,1.0),(1.0-smoothstep(-0.06,0.12,e.y)));
    c+=ec*m*1.5; a=max(a,m);
    c+=float3(0.05,0.6,1.0)*exp(-max(de,0.0)/0.028)*0.75;
  }
  float2 mo=g-float2(0.0,-0.06);
  float open=clamp(talk,0.0,1.0);
  float2 mq=mo; mq.y/=0.8+open*1.0;
  float md=max(length(mq-float2(0.0,0.02))-0.125,mq.y-0.025-mq.x*mq.x*0.8);
  float oo=length(mo*float2(1.0,0.85))-0.05;
  float sl2=max(abs(mo.y)-0.012,abs(mo.x)-0.055);
  float dm=mix(mix(md,oo,think),sl2,sleep);
  float mm=1.0-smoothstep(-0.006,0.006,dm);
  float3 mc=mix(float3(0.55,0.5,1.0),float3(0.7,0.92,1.0),(1.0-smoothstep(-0.09,-0.02,mq.y)));
  c+=mc*mm*1.35; a=max(a,mm);
  c+=float3(0.35,0.45,1.0)*exp(-max(dm,0.0)/0.016)*0.4;
  return float4(c,a);
}
float3 bubble(float3 ro,float3 rd,float3 c,float r,inout float tb,inout float ab){
  float3 oc=ro-c; float b=dot(oc,rd); float h=b*b-dot(oc,oc)+r*r;
  if(h<0.0){float dd=length(cross(c-ro,rd))-r; return dd<0.3?float3(0.25,0.6,1.0)*exp(-max(dd,0.0)/0.03)*0.12:float3(0.0);}
  float tt=-b-sqrt(h); float3 p=ro+rd*tt; float3 n=(p-c)/r;
  float fr=pow(max(1.0-abs(dot(n,rd)),0.0),2.6);
  float3 ir=mix(float3(0.3,0.85,1.0),float3(0.85,0.45,1.0),0.5+0.5*sin(n.x*4.0+n.y*3.0+1.0));
  float hl=pow(max(dot(n,normalize(float3(-0.5,0.7,0.6))),0.0),30.0);
  if(tt<tb){tb=tt; ab=max(ab,fr*0.9+0.1);}
  float hl2=pow(max(dot(n,normalize(float3(0.5,-0.6,0.5))),0.0),40.0);
  float3 inside=mix(float3(0.03,0.12,0.5),float3(0.25,0.5,1.0),(1.0-smoothstep(-0.9,0.4,n.y)))*(1.0-fr)*0.5;
  return ir*(fr*2.4+0.08)+float3(1.0)*hl*2.4+float3(0.7,0.85,1.0)*hl2*0.8+inside;
}
// color según la portada: gira el tono alrededor del eje gris (mantiene la luz y las sombras)
float3 retinta(float3 c){
  float k=0.57735; float3 kv=float3(k);
  float ca=cos(hue),sa=sin(hue);
  float3 r=c*ca+cross(kv,c)*sa+kv*dot(kv,c)*(1.0-ca);
  float l0=dot(c,float3(0.2126,0.7152,0.0722)); float l1=dot(r,float3(0.2126,0.7152,0.0722));
  r*=mix(1.0,clamp(l0/max(l1,0.001),0.55,1.25),0.6);
  float l=dot(r,float3(0.2126,0.7152,0.0722));
  return max(mix(float3(l),r,sat),0.0);
}
float4 scene(float2 uv){
  float3 ro=float3(0.0,0.0,9.0); float3 rd=normalize(float3(uv,-9.0));
  float3 col=float3(0.0); float alpha=0.0;
  float alive=1.0-sleep*0.7;
  // estrellitas de fondo
  float2 gp=uv*7.0; float2 cell=floor(gp); float2 fp=fract(gp)-0.5;
  float hs=h1(cell.x*17.0+cell.y*131.0);
  if(hs>0.72){float2 o=float2(h1(hs*9.1),h1(hs*3.7))-0.5; float dd=length(fp-o*0.6);
    float tw=0.5+0.5*sin(t*(1.0+2.0*h1(hs*5.3))+hs*40.0);
    float3 sc=mix(float3(0.3,0.8,1.0),float3(0.7,0.5,1.0),step(0.86,hs));
    float sz=0.012+0.02*h1(hs*2.9);
    col+=sc*(exp(-dd*dd/(sz*sz))*2.0+exp(-dd/(sz*2.5))*0.25)*tw*(0.5+0.5*alive)*(1.0-smoothstep(1.2,3.4,length(uv)));}
  // puntos de luz alrededor, de varios tamaños
  for(int i=0;i<16;i++){float4 D=dots[i]; float2 dv=uv-D.xy; float dd2=dot(dv,dv); float s2=D.z*D.z;
    if(dd2<s2*144.0){float dd=sqrt(dd2);
      float3 dc=D.w>0.0?float3(0.25,0.85,1.0):float3(0.62,0.42,1.0);
      col+=dc*(exp(-dd2/s2)*1.6+exp(-dd/(D.z*1.8))*0.3)*abs(D.w);}
  }
  // el reflejo de luz del suelo
  float2 fq=uv-float2(0.0,-1.38); float fl=exp(-(fq.x*fq.x/0.35+fq.y*fq.y/0.003))*1.5+exp(-(fq.x*fq.x/0.9+fq.y*fq.y/0.02))*0.35;
  col+=float3(0.1,0.3,1.0)*fl*(1.0-gBob*2.0+beat*0.5)*(1.0-sleep*0.4);
  // el cuerpo
  float tb=1000000000.0; float dmin=1000000000.0;
  {
    // (solo se busca el cuerpo cerca de él: lejos, el halo se calcula sin buscar)
    float3 oc=ro-float3(0.0,gBob,0.0); float b=dot(oc,rd); float c2=dot(oc,oc)-b*b;
    float perp=sqrt(max(c2,0.0));
    if(perp>1.45){dmin=(perp-1.1)*0.9;}
    else{
      float h=1.45*1.45-c2;
      float tt=-b-sqrt(h); float tend=-b+sqrt(h);
      for(int i=0;i<44;i++){
        float3 p=ro+rd*tt; float d=sdf(toLocal(p));
        dmin=min(dmin,d);
        if(d<0.002){tb=tt;break;}
        tt+=d*0.92; if(tt>tend)break;
      }
    }
  }
  float hit=step(tb,100000000.0);
  // burbujas (antes del cuerpo, para saber cuál tapa a cuál)
  float tbub=1000000000.0; float abub=0.0; float3 bc=float3(0.0);
  for(int i=0;i<4;i++){float3 c=bub[i].xyz; float r=bub[i].w;
    float tbi=1000000000.0; float abi=0.0; float3 bcol=bubble(ro,rd,c,r,tbi,abi);
    float tcen=dot(c-ro,rd);
    float vis=(hit<0.5)?1.0:((tbi<100000000.0)?step(tbi,tb):step(tcen,tb));
    bc+=bcol*vis*(0.4+0.6*alive);
    if(tbi<100000000.0&&vis>0.5){abub=max(abub,abi);}
  }
  // el anillo
  float3 rn=normalize(float3(0.0,1.0,0.24)); rn.xy=r2(-0.32)*rn.xy;
  float3 rc=float3(-0.12,-0.2,0.0);
  float dn=dot(rd,rn); float3 ringc=float3(0.0);
  float trail=0.0;
  if(abs(dn)>0.0001){
    float tr=dot(rc-ro,rn)/dn; float3 X=ro+rd*tr-rc;
    float3 ux=normalize(cross(rn,float3(0.0,0.0,1.0))); float3 uz=cross(ux,rn);
    float2 pl=float2(dot(X,ux),dot(X,uz)); float rad=length(pl);
    float3 rh=(ux*pl.x+uz*pl.y)/max(rad,0.0001);
    float comp=sqrt(max(1.0-dot(rh,rd)*dot(rh,rd),0.02));
    float ang=atan(pl.y,pl.x);
    float occ=(hit>0.5&&tb<tr)?0.07:1.0;
    float RR=1.62;
    float ds=abs(rad-RR)*comp;
        float hx=mod(ang-rph+3.1416,6.2832)-3.1416; trail=0.55+1.1*(hx<0.0?exp(hx*0.9):exp(-hx*14.0));
    float3 rcol=mix(float3(0.3,0.95,1.0),float3(0.65,0.38,1.0),smoothstep(0.2,1.0,-pl.x/RR)*0.9);
    float core=exp(-sq(ds/0.024));
    ringc+=rcol*(core*2.4+exp(-ds/0.045)*0.8+exp(-ds/0.16)*0.2)*trail*occ;
    ringc+=float3(0.85,1.0,1.0)*core*(hx<0.0?exp(hx*5.0):exp(-hx*30.0))*1.5*occ;
    // segundo anillo de energía al bailar (como una estela)
    if(energy>0.02){float RR2=1.85+0.05*sin(t*2.0); float ds2=abs(rad-RR2)*comp;
      float hd2=mod(ang+rph*1.3,6.2832);
      ringc+=float3(0.3,0.9,1.0)*exp(-sq(ds2/0.012))*exp(-hd2*0.7)*energy*1.3*occ;}
    // chispas en remolino alrededor
    for(int i=0;i<22;i++){float4 S=spk[i]; float2 dv=uv-S.xy; float dd2=dot(dv,dv); float s2=S.z*S.z;
      if(dd2<s2*225.0){float dd=sqrt(dd2);
        float vis=(hit>0.5&&tb<spz[i])?0.0:1.0;
        float3 pc=S.w>0.0?float3(0.35,0.95,1.0):float3(0.7,0.5,1.0);
        ringc+=pc*(exp(-dd2/s2)*1.5+exp(-dd/(S.z*3.0))*0.15)*vis*abs(S.w);}
    }
  }
  // halo del cuerpo
  float halo=hit>0.5?0.0:1.0;
  float aa=hit>0.5?0.0:1.0-smoothstep(0.0,gPx*1.6,dmin);
  col+=float3(0.2,0.85,1.0)*aa*1.1; alpha=max(alpha,aa);
  col+=(float3(0.02,0.14,1.0)*exp(-max(dmin,0.0)*4.5)*0.42+float3(0.2,0.8,1.0)*exp(-max(dmin,0.0)*32.0)*0.95)*halo*(1.0+beat*0.6)*(1.0-sleep*0.5);
  if(hit>0.5){
    float3 p=ro+rd*tb; float3 q=toLocal(p); float3 n=nrm(q);
    float3 v=-rd; v.xz=float2(rot.x*v.x+rot.y*v.z,-rot.y*v.x+rot.x*v.z); v.xy=float2(rot.z*v.x+rot.w*v.y,-rot.w*v.x+rot.z*v.y);
    float ndv=clamp(dot(n,v),0.0,1.0);
    float fres=pow(1.0-ndv,2.3);
    float edgeT=1.0-ndv;
    // por dentro: el rayo entra, se dobla (refracción) y sale por detrás; cuanto más gelatina cruza, más oscuro (como el agua)
    float3 rdl=-v;
    float3 rr=refract(rdl,n,0.76);
    float3 p0=q-n*0.03; float3 Sc=float3(1.0,0.96,0.86); float3 ea=rr/Sc; float3 eb=p0/Sc;
    float qa=dot(ea,ea); float qb=dot(ea,eb); float disc=qb*qb-qa*(dot(eb,eb)-1.0);
    float th=disc>0.0?max((-qb+sqrt(disc))/qa,0.03):0.03;
    th=max(th-sdf(p0+rr*th)*1.1,0.03);
    float3 p2=p0+rr*th;
    float3 n2=normalize(p2/(Sc*Sc));
    float trans=exp(-th*1.35);
    float3 deep=float3(0.003,0.06,0.3); float3 mid=float3(0.02,0.27,1.25); float3 rim=float3(0.18,0.9,1.05); float3 vio=float3(0.72,0.4,1.15);
    // hilos de luz por dentro, como agua que se mueve
    float fil=sin(p2.x*4.5+sin(p2.y*3.7+t*0.5)*1.8+t*0.35)*sin(p2.y*5.2-t*0.45+sin(p2.z*4.0+p2.x*2.0)*1.4);
    float inner=smoothstep(0.55,1.0,abs(fil));
    float3 c=mix(deep,mid,clamp(pow(trans,0.7)*1.2+0.12*inner,0.0,1.0));
    c+=float3(0.02,0.3,1.2)*smoothstep(0.3,0.95,edgeT)*0.55;
    // capas de gelatina por dentro: velos de luz que se ven al cruzarlos de lado
    float em=0.0;
    for(int k=0;k<8;k++){
      float3 pk=q+rr*(th*(float(k)+0.5)/8.0);
      float f1=abs(length(pk-float3(0.18,-0.12,-0.1))-0.62-0.06*sin(3.0*pk.y+t*0.7));
      float f2=abs(length(pk-float3(-0.22,0.18,-0.05))-0.5-0.05*sin(4.0*pk.x-t*0.6));
      float f3=abs(pk.y*0.8+pk.x*0.45+0.15*sin(pk.z*3.0+t*0.5)-0.25);
      em+=exp(-f1*f1/0.0007)*1.2+exp(-f2*f2/0.0005)*0.5+exp(-f3*f3/0.0015)*0.25;
    }
    em*=th/8.0*(0.35+0.65*smoothstep(0.05,0.5,edgeT));
    c+=mix(float3(0.1,0.5,1.0),float3(0.45,0.35,1.0),(1.0-smoothstep(-0.7,0.1,q.x+0.3*q.y)))*em*1.1;
    c+=float3(0.3,0.8,1.0)*pow(max(dot(reflect(rr,n2),normalize(float3(-0.4,0.8,-0.3))),0.0),24.0)*0.5;
    // el borde de delante
    // el borde: una banda de luz ancha (cian arriba y abajo, violeta a la izquierda, más suave a la derecha)
    float rimV=0.55+0.65*smoothstep(-0.7,0.6,n.y*0.8-n.x*0.35)+0.15*sin(atan(n.y,n.x)*3.0+t*0.6);
    float vm=(1.0-smoothstep(-0.65,0.15,n.x+n.y*0.3));
    float3 rimC=mix(float3(0.5,0.97,1.05),float3(0.82,0.58,1.08),vm);
    float band=smoothstep(0.58,0.97,edgeT);
    c=mix(c,rimC*1.6*rimV,band*0.85);
    c+=rimC*pow(edgeT,5.0)*0.9*rimV;
    c+=vio*smoothstep(0.3,0.95,edgeT)*(1.0-smoothstep(-0.6,0.2,n.x+n.y*0.3))*1.4;
    float3 L=normalize(float3(-0.55,0.75,0.55));
    float3 hv=normalize(L+v);
    float lam=max(dot(n,L),0.0);
    c+=float3(0.45,0.9,1.0)*pow(edgeT,2.4)*pow(lam,2.5)*1.0;
    c+=float3(0.9,0.97,1.0)*pow(max(dot(n,hv),0.0),300.0)*0.7;
    float2 nd=normalize(n.xy+0.0001);
    float st1=exp(-sq((edgeT-0.7-0.04*sin(atan(nd.y,nd.x)*4.0+t*0.5))/0.03))*smoothstep(0.25,0.85,dot(nd,normalize(float2(-0.55,0.85))));
    float st2=exp(-sq((edgeT-0.82)/0.025))*smoothstep(0.4,0.9,dot(nd,normalize(float2(0.95,0.3))));
    c+=float3(0.6,0.95,1.0)*st1*0.8+float3(0.35,0.9,1.0)*st2*0.6;
    // reflejos como de cristal
    float3 rf=reflect(-v,n);
    float win2=smoothstep(0.84,0.97,rf.x)*smoothstep(-0.5,0.2,rf.y);
    c+=float3(0.35,0.85,1.0)*win2*0.6*smoothstep(0.6,0.97,edgeT);
    float3 L2=normalize(float3(0.6,-0.5,0.5));
    c+=float3(0.3,0.75,1.0)*pow(edgeT,2.0)*pow(max(dot(n,L2),0.0),3.0)*0.5;
    c=pow(max(c,0.0),float3(1.12))*1.08;
    c*=(1.0+beat*0.35+energy*0.1)*(1.0-sleep*0.35);
    // la cara
    float facing=smoothstep(0.15,0.55,q.z);
    float4 fc=face(q.xy);
    c=mix(c,fc.rgb,fc.a*facing)+fc.rgb*(1.0-fc.a)*facing*(1.0-sleep*0.4);
    col=c+col*0.0; alpha=1.0;
  }
  col+=ringc+bc;
  // zzz al dormir
  if(sleep>0.01){for(int i=0;i<3;i++){float fi=float(i);float ph=fract(t*0.22+fi/3.0);
    float2 zp=float2(0.85+ph*0.45+0.06*sin(t+fi),0.9+ph*0.8); float2 z=(uv-zp)/(0.07+ph*0.07);
    float zd=min(min(abs(z.y-0.8),abs(z.y+0.8)),abs(z.x-z.y)); zd=max(zd,abs(z.x)-0.8); zd=max(zd,abs(z.y)-0.9);
    col+=float3(0.6,0.85,1.0)*(1.0-smoothstep(0.1,0.28,zd))*sin(ph*3.1416)*sleep;}}
  col=retinta(col);
  float lc=max(col.r,max(col.g,col.b)); col*= (1.0-exp(-lc*1.35))/max(lc,0.0001); col=mix(col,float3(max(col.r,max(col.g,col.b))),smoothstep(1.6,3.0,lc)*0.3);
  float mx=max(col.r,max(col.g,col.b));
  alpha=max(alpha,max(mx,abub));
  return float4(col,alpha);
}
half4 main(float2 fc){
  float s=min(res.x,res.y);
  float2 uv=float2(fc.x-0.5*res.x,0.5*res.y-fc.y)/s*4.0;
  uv.y-=0.12;
  float4 o=scene(uv);
  float2 e=fc/res; float edge=smoothstep(0.0,0.06,e.x)*(1.0-smoothstep(0.94,1.0,e.x))*smoothstep(0.0,0.06,e.y)*(1.0-smoothstep(0.94,1.0,e.y));
  return half4(o.rgb*edge,o.a*edge);
}
"""
}

/** Lo que se va suavizando de un fotograma a otro. */
private class MascotaSt { var think = 0f; var sleep = 0f; var energy = 0f; var talk = 0f; var blink = 0f; var nextBlink = 2000L; var blinkAt = -1L; var t0 = 0L; var prev = 0L; var hue = 0f; var sat = 1f
    var rph = 0.0; var bph = 0.0; var sph = 0.0 }

/**
 * Lo que el dibujo necesita y es igual en toda la mascota (el giro y el aplastón del cuerpo, los brazos, dónde están los
 * puntos de luz, las burbujas y las chispas): se calcula aquí una vez por fotograma, y no en cada punto de la pantalla.
 * (Lo mismo que hace la vista previa; en Double para que salga igual en todos los móviles.)
 */
internal class MascotaCuadro {
    val rot = FloatArray(4); val isq = FloatArray(2); val ib = FloatArray(2)
    val aL = FloatArray(3); val tL = FloatArray(3); val aR = FloatArray(3); val tR = FloatArray(3)
    val dots = FloatArray(64); val bub = FloatArray(16); val spk = FloatArray(88); val spz = FloatArray(22)
    var gBob = 0f; var gWob = 0f

    fun calcula(t: Double, beat: Double, think: Double, sleep: Double, energy: Double, bph: Double, sph: Double) {
        val alive = 1 - sleep * 0.7
        val side = if (floor(t * 1.9).toLong() % 2L == 0L) -1.0 else 1.0
        val wave = max(0.0, sin(t * 0.45 - 1)).pow(10) * (1 - energy) * (1 - sleep) * (1 - think)
        gBob = (0.07 * sin(t * 1.3) * alive + beat * 0.14 - sleep * 0.05).toFloat()
        val gSq = beat * 0.09 - 0.02 * sleep
        val gYaw = 0.28 * sin(t * 0.5) * alive + energy * 0.45 * sin(t * 1.9 * PI * 0.5) + think * 0.25 - 0.1
        val gTilt = 0.26 + 0.06 * sin(t * 0.7) + think * 0.12 + energy * 0.12 * side * beat
        gWob = (0.03 + energy * 0.03 + beat * 0.04).toFloat()
        val gArmL = -0.7 + wave * (1.9 + 0.45 * sin(t * 11)) + energy * (0.6 + 1.3 * beat * (if (side > 0) 1.0 else 0.4)) + think * 0.4 - sleep * 0.3
        val gArmR = -0.7 + energy * (0.6 + 1.3 * beat * (if (side < 0) 1.0 else 0.4)) + think * 1.4 - sleep * 0.3
        val gLenL = 0.06 + 0.3 * (wave * 1.5 + energy + think * 0.3).coerceIn(0.0, 1.0)
        val gLenR = 0.06 + 0.3 * (energy + think).coerceIn(0.0, 1.0)
        rot[0] = cos(gYaw).toFloat(); rot[1] = sin(gYaw).toFloat(); rot[2] = cos(gTilt).toFloat(); rot[3] = sin(gTilt).toFloat()
        isq[0] = (1 / (1 + gSq * 0.7)).toFloat(); isq[1] = (1 / (1 - gSq)).toFloat()
        // los brazos: el hombro, la mano (y 1/largo², para el dibujo)
        val kL = 0.6 + 0.4 * ss(0.06, 0.2, gLenL); val kR = 0.6 + 0.4 * ss(0.06, 0.2, gLenR)
        val aLx = -0.66 * kL; val aLy = -0.36 * kL; val aLz = 0.2 * kL
        val tLx = aLx - gLenL * cos(gArmL); val tLy = aLy + gLenL * sin(gArmL); val tLz = aLz + gLenL * 0.3
        val aRx = 0.68 * kR; val aRy = -0.34 * kR; val aRz = 0.2 * kR
        val tRx = aRx + gLenR * cos(gArmR); val tRy = aRy + gLenR * sin(gArmR); val tRz = aRz + gLenR * 0.3
        aL[0] = aLx.toFloat(); aL[1] = aLy.toFloat(); aL[2] = aLz.toFloat(); tL[0] = tLx.toFloat(); tL[1] = tLy.toFloat(); tL[2] = tLz.toFloat()
        aR[0] = aRx.toFloat(); aR[1] = aRy.toFloat(); aR[2] = aRz.toFloat(); tR[0] = tRx.toFloat(); tR[1] = tRy.toFloat(); tR[2] = tRz.toFloat()
        ib[0] = (1 / ((tLx - aLx) * (tLx - aLx) + (tLy - aLy) * (tLy - aLy) + (tLz - aLz) * (tLz - aLz))).toFloat()
        ib[1] = (1 / ((tRx - aRx) * (tRx - aRx) + (tRy - aRy) * (tRy - aRy) + (tRz - aRz) * (tRz - aRz))).toFloat()
        // los puntos de luz de alrededor: dónde, tamaño y brillo (negativo: violeta)
        for (i in 0 until 16) {
            val fi = i.toDouble()
            val an = h1(fi * 3.7 + 1) * 6.2832 + 0.05 * sin(t * 0.3 + fi); val rr = 1.35 + 0.75 * h1(fi * 5.1 + 2)
            val tw = (0.55 + 0.45 * sin(t * (0.8 + 1.5 * h1(fi * 2.2)) + fi * 2)) * (0.45 + 0.55 * alive)
            dots[i * 4] = (cos(an) * rr * 1.12 + 0.03 * sin(t * 0.5 + fi * 1.7)).toFloat()
            dots[i * 4 + 1] = (sin(an) * rr * 0.92 + 0.05 + 0.03 * cos(t * 0.4 + fi)).toFloat()
            dots[i * 4 + 2] = (0.018 + 0.022 * h1(fi * 9.3)).toFloat()
            dots[i * 4 + 3] = (if (h1(fi * 7.9) >= 0.62) -tw else tw).toFloat()
        }
        // las burbujas: flotan cerca de donde están en la imagen (arriba a la derecha, a la izquierda, la grande abajo a la derecha y una pequeñita)
        for (i in 0 until 4) {
            val fi = i.toDouble(); val an = bph * 1.4 + fi * 1.9
            bub[i * 4] = (BA[i * 4] + 0.07 * cos(an) + 0.03 * sin(t * 0.9 + fi)).toFloat()
            bub[i * 4 + 1] = (BA[i * 4 + 1] + 0.09 * sin(an * 1.3 + fi) + 0.05 * sin(t * 0.9 + fi * 2.0)).toFloat()
            bub[i * 4 + 2] = BA[i * 4 + 2].toFloat(); bub[i * 4 + 3] = BA[i * 4 + 3].toFloat()
        }
        // las chispas que dan vueltas con el anillo: en la pantalla, dónde caen, su tamaño ahí, su brillo y a qué distancia están
        for (i in 0 until 22) {
            val fi = i.toDouble()
            val pr = 1.35 + 0.85 * h1(fi * 3.1); val pa = h1(fi * 7.7) * 6.2832 + sph * (0.25 + 0.35 * h1(fi * 1.3)); val ofs = (h1(fi * 5.9) - 0.5) * 0.35
            val ca = cos(pa) * pr; val sa = sin(pa) * pr
            val wx = RC[0] + UX[0] * ca + UZ[0] * sa + RN[0] * ofs; val wy = RC[1] + UX[1] * ca + UZ[1] * sa + RN[1] * ofs; val wz = RC[2] + UX[2] * ca + UZ[2] * sa + RN[2] * ofs
            val a = (0.6 + 0.4 * sin(t * 3 + fi * 2)) * (0.35 + 0.65 * energy + 0.3 * think)
            val lam = (9.0 - wz) / 9.0
            spk[i * 4] = (wx / lam).toFloat(); spk[i * 4 + 1] = (wy / lam).toFloat(); spk[i * 4 + 2] = ((0.012 + 0.012 * h1(fi * 2.3)) / lam).toFloat()
            spk[i * 4 + 3] = (if (h1(fi * 4.4) >= 0.7) -a else a).toFloat()
            spz[i] = sqrt(wx * wx + wy * wy + (wz - 9.0) * (wz - 9.0)).toFloat()
        }
    }

    companion object {
        fun h1(n: Double): Double { val x = sin(n * 127.1) * 43758.5453; return x - floor(x) }
        fun ss(a: Double, b: Double, x: Double): Double { val k = ((x - a) / (b - a)).coerceIn(0.0, 1.0); return k * k * (3 - 2 * k) }
        // el plano del anillo (el mismo que en el dibujo)
        private val RN: DoubleArray; private val UX: DoubleArray; private val UZ: DoubleArray
        private val RC = doubleArrayOf(-0.12, -0.2, 0.0)
        private val BA = doubleArrayOf(0.86, 1.12, 0.4, 0.115, -1.36, 0.02, 0.5, 0.11, 1.05, -0.86, 0.6, 0.155, -1.38, 0.68, 0.2, 0.06)
        init {
            val l = sqrt(1.0 + 0.24 * 0.24); val n0 = 0.0; val n1 = 1.0 / l; val n2 = 0.24 / l
            val c = cos(-0.32); val s = sin(-0.32)
            RN = doubleArrayOf(c * n0 + s * n1, -s * n0 + c * n1, n2)
            val ux = doubleArrayOf(RN[1], -RN[0], 0.0); val lu = sqrt(ux[0] * ux[0] + ux[1] * ux[1])
            UX = doubleArrayOf(ux[0] / lu, ux[1] / lu, 0.0)
            UZ = doubleArrayOf(UX[1] * RN[2] - UX[2] * RN[1], UX[2] * RN[0] - UX[0] * RN[2], UX[0] * RN[1] - UX[1] * RN[0])
        }
    }
}

/** Nova, con cuerpo y animada (tamaño: lo que mide de lado; [activa]: si se ve, porque si algo la tapa se queda quieta y no gasta). */
@Composable
internal fun NovaMascota(tam: Dp, modifier: Modifier = Modifier, activa: () -> Boolean = { true }) {
    val shader = remember {
        if (Build.VERSION.SDK_INT >= 33 && !Nativo.lite()) try { android.graphics.RuntimeShader(Mascota.AGSL).also { Mascota.conShader = true } }
        catch (e: Throwable) { Mascota.shaderErr = (e.message ?: e.toString()).take(300); Mascota.conShader = false; Nativo.note("mascota: shader: ${Mascota.shaderErr}"); null }
        else null
    }
    val st = remember { MascotaSt() }
    val cu = remember { MascotaCuadro() }
    var tick by remember { mutableLongStateOf(0L) }
    // (a 30 fotogramas por segundo: va igual de suave y gasta la mitad; dormida, a 15)
    val lento = remember { Nativo.lite() || Nativo.reduceMotion() }
    val act by rememberUpdatedState(activa)
    // (si el móvil va tan justo que los fotogramas tardan mucho —un móvil sin tarjeta gráfica que la ayude—, va a 4 por segundo)
    LaunchedEffect(Unit) {
        var prev = 0L; var carga = 0f; var espera = 0L
        while (true) {
            if (!act()) { prev = 0L; delay(400); continue }
            withFrameNanos { tick = it / 1_000_000L }
            // (lo que tarda de más cada fotograma, sin contar la espera)
            if (prev > 0L) { carga = carga * 0.85f + max(0L, tick - prev - espera) * 0.15f; Mascota.carga = carga }
            prev = tick
            // (y si va justo, a 15; si va muy mal —el emulador de las pruebas, que dibuja sin tarjeta gráfica—, casi quieta)
            espera = when { carga > 300f -> 1500L; carga > 120f -> 250L; carga > 45f || lento || st.sleep > 0.8f -> 60L; else -> 28L }
            delay(espera)
        }
    }
    Canvas(modifier.size(tam).semantics { contentDescription = "Nova" }) {
        val now = tick
        if (now == 0L) return@Canvas
        if (st.t0 == 0L) { st.t0 = now; st.prev = now }
        val t = (now - st.t0) / 1000f
        // (lo que se suaviza va por tiempo, no por fotogramas: igual en un móvil rápido que en uno lento)
        val dt = ((now - st.prev).coerceIn(0L, 3000L)) / 1000f; st.prev = now
        val k = 1f - exp(-dt / 0.25f)
        val m = Mascota.modo(SystemClock.uptimeMillis()); Mascota.ultModo = m; Mascota.fotogramas++
        st.think += ((if (m == "piensa") 1f else 0f) - st.think) * k
        st.sleep += ((if (m == "duerme") 1f else 0f) - st.sleep) * (1f - exp(-dt / 0.6f))
        st.energy += ((if (m == "baila") 1f else 0f) - st.energy) * k
        val beat = Mascota.golpe(SystemClock.uptimeMillis(), m == "baila")
        val ta = if (m == "habla") max(0f, sin(t * 13f) * 0.6f + sin(t * 7.3f) * 0.4f) * (if (sin(t * 1.7f) > -0.6f) 1f else 0f) else 0f
        st.talk += (ta - st.talk) * (1f - exp(-dt / 0.05f))
        if (now > st.t0 + st.nextBlink) { st.blinkAt = now; st.nextBlink = (now - st.t0) + 2200L + (Math.random() * 2500).toLong() }
        val bt = if (st.blinkAt > 0) (now - st.blinkAt) / 160f else 9f
        st.blink = if (m == "duerme") 0f else if (bt < 1f) sin(bt * PI.toFloat()) else 0f
        // el color (de la portada, si se quiere): va despacio, por el camino corto
        val obj = Mascota.colorObjetivo(SystemClock.uptimeMillis())
        var dh = obj[0] - st.hue; while (dh > PI) dh -= (2 * PI).toFloat(); while (dh < -PI) dh += (2 * PI).toFloat()
        val kc = 1f - exp(-dt / 0.8f)
        st.hue += dh * kc; if (st.hue > PI) st.hue -= (2 * PI).toFloat(); if (st.hue < -PI) st.hue += (2 * PI).toFloat()
        st.sat += (obj[1] - st.sat) * kc
        Mascota.tono = st.hue; Mascota.satur = st.sat
        if (shader != null) {
            shader.setFloatUniform("res", size.width, size.height)
            shader.setFloatUniform("t", t); shader.setFloatUniform("beat", beat); shader.setFloatUniform("talk", st.talk)
            shader.setFloatUniform("blink", st.blink); shader.setFloatUniform("think", st.think); shader.setFloatUniform("sleep", st.sleep)
            shader.setFloatUniform("energy", st.energy); shader.setFloatUniform("hue", st.hue); shader.setFloatUniform("sat", st.sat)
            // el baile, los gestos y lo que hay alrededor (una vez por fotograma, aquí; el dibujo solo los usa)
            val alive = 1.0 - st.sleep * 0.7
            // (los giros se van sumando: si cambia de velocidad al empezar a bailar, sigue seguido, sin dar un salto)
            st.rph = (st.rph + dt * (0.9 + st.energy * 1.6 - st.sleep * 0.6)) % (20 * PI)
            st.bph += dt * 0.18 * (1 + st.energy * 1.5) * alive
            st.sph += dt * (1 + st.energy * 2.5) * alive
            cu.calcula((now - st.t0) / 1000.0, beat.toDouble(), st.think.toDouble(), st.sleep.toDouble(), st.energy.toDouble(), st.bph, st.sph)
            shader.setFloatUniform("gBob", cu.gBob); shader.setFloatUniform("gWob", cu.gWob); shader.setFloatUniform("rph", st.rph.toFloat())
            shader.setFloatUniform("rot", cu.rot); shader.setFloatUniform("isq", cu.isq); shader.setFloatUniform("ib", cu.ib)
            shader.setFloatUniform("aL", cu.aL); shader.setFloatUniform("tL", cu.tL); shader.setFloatUniform("aR", cu.aR); shader.setFloatUniform("tR", cu.tR)
            shader.setFloatUniform("dots", cu.dots); shader.setFloatUniform("bub", cu.bub); shader.setFloatUniform("spk", cu.spk); shader.setFloatUniform("spz", cu.spz)
            shader.setFloatUniform("gPx", 4f / min(size.width, size.height))
            drawRect(ShaderBrush(shader))
        } else mascotaSencilla(t, beat, st)
    }
}

/** El color de Nova, girado hacia el de la portada (para la versión sencilla). */
private fun tinte(c: Color, st: MascotaSt): Color {
    if (abs(st.hue) < 0.01f && st.sat > 0.99f) return c
    val k = 0.57735f; val ca = kotlin.math.cos(st.hue); val sa = sin(st.hue)
    val r = c.red; val g = c.green; val b = c.blue; val d = k * (r + g + b)
    // (giro alrededor del eje gris, como en el shader)
    var nr = r * ca + (k * b - k * g) * sa + k * d * (1 - ca)
    var ng = g * ca + (k * r - k * b) * sa + k * d * (1 - ca)
    var nb = b * ca + (k * g - k * r) * sa + k * d * (1 - ca)
    val l = 0.2126f * nr + 0.7152f * ng + 0.0722f * nb
    nr = l + (nr - l) * st.sat; ng = l + (ng - l) * st.sat; nb = l + (nb - l) * st.sat
    return Color(nr.coerceIn(0f, 1f), ng.coerceIn(0f, 1f), nb.coerceIn(0f, 1f), c.alpha)
}

/** Sin shader (Android 12 o menos, o animaciones ligeras): la misma Nova con formas sencillas. */
private fun DrawScope.mascotaSencilla(t: Float, beat: Float, st: MascotaSt) {
    val w = size.minDimension; val c = Offset(size.width / 2f, size.height / 2f - w * (0.03f + 0.015f * sin(t * 1.3f) - beat * 0.02f))
    val r = w * 0.24f * (1f + 0.015f * sin(t * 1.6f)) * (1f + beat * 0.04f)
    val dim = 1f - st.sleep * 0.35f
    fun T(c: Long) = tinte(Color(c), st)
    // el halo y la luz del suelo
    drawCircle(Brush.radialGradient(listOf(T(0xFF2F5BFF).copy(alpha = .45f * dim), Color.Transparent), c, r * 2.1f), r * 2.1f, c)
    drawOval(Brush.radialGradient(listOf(T(0xFF2A4BFF).copy(alpha = .5f * dim), Color.Transparent), Offset(size.width / 2f, size.height * 0.84f), w * 0.3f),
        Offset(size.width / 2f - w * 0.3f, size.height * 0.84f - w * 0.035f), Size(w * 0.6f, w * 0.07f))
    val ring = Brush.linearGradient(listOf(T(0xFFB07CFF), T(0xFF55F0FF), T(0xFF55F0FF)), Offset(c.x - w * 0.4f, c.y), Offset(c.x + w * 0.4f, c.y))
    val rw = w * 0.82f; val rh = rw * 0.24f
    // anillo de atrás, cuerpo, anillo de delante
    rotate(-18f, c) { drawArc(ring, 180f, 180f, false, Offset(c.x - rw / 2, c.y - rh / 2 + r * 0.2f), Size(rw, rh), style = Stroke(w * 0.012f), alpha = .8f * dim) }
    drawCircle(Brush.radialGradient(listOf(T(0xFF061A70), T(0xFF0A2AB0), T(0xFF1E5BFF), T(0xFF7FE8FF)), Offset(c.x, c.y), r * 1.02f), r, c, alpha = dim)
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .3f), Color.Transparent), Offset(c.x - r * 0.4f, c.y - r * 0.45f), r * 0.4f), r * 0.4f, Offset(c.x - r * 0.4f, c.y - r * 0.45f))
    rotate(-18f, c) { drawArc(ring, 0f, 180f, false, Offset(c.x - rw / 2, c.y - rh / 2 + r * 0.2f), Size(rw, rh), style = Stroke(w * 0.014f), alpha = dim) }
    // la cara
    val face = T(0xFFBFF6FF)
    val ey = c.y - r * 0.18f - st.think * r * 0.1f; val ex = r * 0.42f
    for (s in listOf(-1f, 1f)) {
        val ec = Offset(c.x + s * ex, ey)
        when {
            st.sleep > 0.5f -> drawArc(face, 20f, 140f, false, Offset(ec.x - r * 0.16f, ec.y - r * 0.2f), Size(r * 0.32f, r * 0.2f), style = Stroke(r * 0.05f, cap = StrokeCap.Round))
            st.think > 0.5f -> drawCircle(face, r * 0.08f, ec)
            else -> drawArc(face, 200f, 140f, false, Offset(ec.x - r * 0.17f, ec.y - r * 0.1f), Size(r * 0.34f, r * 0.3f * (1f - st.blink * 0.8f)), style = Stroke(r * 0.09f, cap = StrokeCap.Round))
        }
    }
    val mc = Offset(c.x, c.y + r * 0.14f)
    if (st.sleep > 0.5f) drawLine(face, Offset(mc.x - r * 0.05f, mc.y), Offset(mc.x + r * 0.05f, mc.y), r * 0.03f, StrokeCap.Round)
    else if (st.think > 0.5f) drawCircle(face, r * 0.05f, mc)
    else drawArc(T(0xFFC9B8FF), 0f, 180f, true, Offset(mc.x - r * 0.15f, mc.y - r * 0.12f), Size(r * 0.3f, r * (0.24f + st.talk * 0.25f)))
}
