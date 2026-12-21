package __PACKAGE__

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mascota Nova: Nova con cuerpo. Una burbuja de gelatina azul, translúcida, con su anillo de planeta, sus ojos
 * sonrientes, burbujas y luces alrededor (de la imagen que hizo Anderson).
 *
 * (8.4 beta 12) Ahora en 3D de verdad: se dibuja en vivo con un shader (AGSL, Android 13 o más) que la «ve» con volumen.
 * Por dentro, un núcleo azul noche más pequeño, con los mismos bultos que el cuerpo y un poco de luz en el centro; alrededor,
 * una capa gorda de gelatina que va de azul intenso a cian casi blanco en el borde (violeta a la izquierda; los colores,
 * medidos en la imagen de Anderson), con vetas de luz finas, pliegues y puntitos de luz que suben por dentro. La luz no gira
 * con ella, así que al girar se nota el volumen. Física de agua: al subir se estira y al bajar se aplasta, al girar la parte
 * de arriba se queda atrás como un flan, tiembla al acabar un gesto o si la tocas, y por la piel le corren ondas pequeñas.
 * Ojos en media luna y boca en D con su lengüita, como en la imagen; con los ojos abiertos, pupila grande del azul de su
 * cuerpo (más honda en el centro, con luz abajo) y dos brillitos, y mirando o pensando, una sonrisita de lado. Hace cosas
 * sola cuando está tranquila (cada 4,5 s una: saluda con la manita, salta, se ríe, mira a los lados o arriba, da una vuelta
 * entera). Los bracitos son de gelatina en dos trozos que se doblan por el codo: la manita va 0,1 s detrás del brazo (y se
 * pasa un poco), así que todo lo que hace con los brazos fluye; quieta, los mece como en el agua. Baila con los dos, uno y
 * luego el otro, habla mirándote y acompañando con la mano, piensa mirando arriba con la manita levantada y se duerme. En
 * Inicio, si la tocas, reacciona (y se despierta): pasa a lo que le toca desde como estaba, poco a poco, sin saltos. Lo de alrededor se funde con la app: el borde es redondo y su brillo suma luz al fondo, sin oscurecerlo.
 * Si se quiere (Ajustes › Detalles › «Mascota del color de la portada»), toma el color de la portada de lo que suena.
 * Va a 60 fotogramas por segundo si el móvil va sobrado (si no, a 30). En móviles más viejos o con «animaciones ligeras»,
 * una versión sencilla con formas.
 */
internal object Mascota {
    /** (lee [Ver.n] para que lo que la enseña se rehaga al encenderla o apagarla en Ajustes) */
    fun on(): Boolean { @Suppress("UNUSED_VARIABLE") val v = Ver.n; return Prefs.bool("mascota", true) }
    /** Si toma el color de la portada de lo que suena (apagado al principio: azul, como la imagen). */
    fun colorOn(): Boolean = Prefs.bool("mascotaColor", false)
    // (para las pruebas y el diagnóstico)
    @Volatile var shaderErr = ""; @Volatile var conShader = false; @Volatile var fotogramas = 0L; @Volatile var ultModo = ""; @Volatile var golpes = 0; @Volatile var carga = 0f
    @Volatile var tono = 0f; @Volatile var satur = 1f; @Volatile var paleta = false; @Volatile var tonoObj = 0f; @Volatile var saturObj = 1f
    @Volatile var accion = 0; @Volatile var toques = 0; @Volatile var tocada = false; @Volatile var fps = 0
    private var actividad = SystemClock.uptimeMillis()
    @Volatile var toquePendiente = false   // (pruebas: como si la tocaran)
    @Volatile var forzado = ""   // (pruebas: un modo fijo)

    /** La han tocado (en Inicio): se despierta si dormía. */
    fun toque() { actividad = SystemClock.uptimeMillis(); toques++ }

    /**
     * 8.4 beta 14 · Que haga algo ahora (el karaoke: saluda al contar 3-2-1, salta con un «¡Perfecto!», da una vuelta con
     * tu récord): 1 saluda · 2 mira arriba · 3 salta · 4 se ríe · 5 mira a los lados · 6 da una vuelta. La que se ve lo hace.
     */
    fun haz(a: Int) { if (a in 1..6) { pedida = a; pedidas++; actividad = SystemClock.uptimeMillis() } }
    @Volatile var pedida = 0; private set
    @Volatile var pedidas = 0; private set
    /** 8.4 beta 14 · Que mueva la boca (como si hablara) hasta entonces (uptime, ms): el karaoke, al darte la nota. */
    @Volatile var hablaHasta = 0L

    /** Qué hace ahora: "habla" · "piensa" · "baila" · "duerme" · "feliz". */
    fun modo(now: Long): String {
        if (forzado.isNotEmpty()) return forzado
        val habla = Voz.speaking || now < hablaHasta
        // (8.4 beta 14 · y en el karaoke, mientras le quita la voz antes de que suene y mientras calcula tu nota)
        val piensa = Remix.busy || LetraNova.estado == "escuchando" || Actuacion.estado == "mezclando" || Karaoke.calificando ||
            (Karaoke.estado == "separando" && !Karaoke.sonando && !Karaoke.acabado && Karaoke.maxPos <= 0.0 && "karaoke" in Ventanas.stack)
        val suena = Bar.playing || Karaoke.sonando
        if (habla || piensa || suena) actividad = now
        return when { habla -> "habla"; piensa -> "piensa"; suena -> "baila"; now - actividad > 60_000 -> "duerme"; else -> "feliz" }
    }

    // el golpe de lo que suena (los graves del espectro: cuando suben de golpe por encima de su media)
    private var media = 0.2f; private var golpeAt = 0L; private var oido = 0L; private var bpmDe = ""; private var bpm = 110.0
    fun golpe(now: Long, baila: Boolean): Float {
        if (!baila) return 0f
        // (8.4 beta 14 · en el karaoke, a los golpes de lo que suena en él: su sonido no pasa por el espectro del reproductor)
        if (Karaoke.sonando) { val g = Karaoke.golpe(); if (g >= 0f) return g }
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
            "mascotaToque" -> { toque(); toquePendiente = true }
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject = JSONObject().put("on", on()).put("shader", conShader).put("err", shaderErr).put("fotogramas", fotogramas).put("modo", ultModo).put("golpes", golpes).put("carga", Math.round(carga))
        .put("color", colorOn()).put("tono", Math.round(tono * 1000) / 1000.0).put("satur", Math.round(satur * 1000) / 1000.0).put("paleta", paleta).put("tonoObj", Math.round(tonoObj * 1000) / 1000.0).put("saturObj", saturObj.toDouble()).put("v", 7).put("fps", fps).put("accion", accion).put("toques", toques).put("tocada", tocada)
        .put("conPortada", JSONArray(try { synchronized(Lib) { Lib.tracks.filter { !it.demo && !it.net && Lib.coverFile(it) != null }.take(4).map { it.id } } } catch (t: Throwable) { emptyList<String>() }))

    /** Nova en 3D (de la vista previa de la mascota, el mismo dibujo; fondo transparente). */
    const val AGSL = """
uniform float2 res;uniform float t;uniform float beat;uniform float talk;uniform float blink;uniform float think;uniform float sleep;uniform float energy;uniform float hue;uniform float sat;
float sq(float x){return x*x;}
float h1(float n){return fract(sin(n*127.1)*43758.5453);}
float2x2 r2(float a){float c=cos(a),s=sin(a);return float2x2(c,-s,s,c);}
float smin(float a,float b,float k){float hm=clamp(0.5+0.5*(b-a)/k,0.0,1.0);return mix(b,a,hm)-k*hm*(1.0-hm);}
float capsule(float3 p,float3 a,float3 b,float ibb,float r0,float r1){float3 pa=p-a,ba=b-a;float hc=clamp(dot(pa,ba)*ibb,0.0,1.0);return length(pa-ba*hc)-mix(r0,r1,hc);}
// (lo calcula la app una vez por fotograma: el giro y el aplastón del cuerpo, los brazos, dónde están los puntos de luz, las burbujas y las chispas)
uniform float gBob;uniform float gWob;uniform float gPx;uniform float rph;uniform float bR;
uniform float4 rot;uniform float2 isq;
uniform float3 aL;uniform float3 eL;uniform float3 fL;uniform float3 tL;uniform float3 aR;uniform float3 eR;uniform float3 fR;uniform float3 tR;uniform float3 ibL;uniform float3 ibR;
uniform float4 cara;uniform float4 cara2;uniform float4 gel;uniform float4 inn[6];uniform float4 dots[16];uniform float4 bub[4];uniform float4 spk[22];uniform float spz[22];
float3 toLocal(float3 p){
  p.y=(p.y-gBob)*isq.y; p.xz*=isq.x;
  p.xz=float2(rot.x*p.x+rot.y*p.z,-rot.y*p.x+rot.x*p.z);
  p.xy=float2(rot.z*p.x+rot.w*p.y,-rot.w*p.x+rot.z*p.y);
  return p;
}
float body(float3 q){
  float3 s=q/float3(1.0,0.96,0.86); s.xz/=1.0-float2(0.05,0.04)*clamp(s.y,-1.2,1.2);
  float tw=gel.x*s.y; s.xz=float2(s.x-tw*s.z,s.z+tw*s.x);
  float d=length(s)-1.0;
  float3 l1=s-float3(-0.12,0.95,0.06); float3 l2=s-float3(0.45,0.78,0.0); float3 l3=s-float3(0.95,-0.15,0.05); float3 l4=s-float3(-0.92,0.38,0.08);
  float3 l5=s-float3(0.5,-0.8,0.15); float3 c1=s-float3(0.76,0.55,0.05); float3 c2=s-float3(-0.7,-0.66,0.1); float3 c3=s-float3(-0.62,0.78,0.05); float3 c4=s-float3(-0.15,-0.98,0.1);
  d-=0.2*exp(-dot(l1,l1)*4.5)+0.07*exp(-dot(l2,l2)*7.0)+0.09*exp(-dot(l3,l3)*5.5)+0.09*exp(-dot(l4,l4)*6.5)+0.06*exp(-dot(l5,l5)*6.0);
  d+=0.07*exp(-dot(c1,c1)*9.0)+0.04*exp(-dot(c2,c2)*8.0)+0.07*exp(-dot(c3,c3)*12.0)+0.04*exp(-dot(c4,c4)*7.0);
  d-=gWob*sin(3.1*s.x+t*1.1)*sin(2.7*s.y+t*1.3+1.0)*sin(2.3*s.z+t*0.8);
  d-=gel.y*sin(10.0*s.x+7.0*s.y+3.0*s.z-gel.z)*sin(8.0*s.y-6.0*s.x+2.0*s.z+gel.z);
  return d*0.85;
}
float armsD(float3 q){
  float jA=capsule(q,aL,eL,ibL.x,0.2,0.16); float jB=capsule(q,eL,fL,ibL.y,0.16,0.13); float jC=capsule(q,fL,tL,ibL.z,0.13,0.115);
  float jD=capsule(q,aR,eR,ibR.x,0.2,0.16); float jE=capsule(q,eR,fR,ibR.y,0.16,0.13); float jF=capsule(q,fR,tR,ibR.z,0.13,0.115);
  float m=min(jA,jB); m=min(m,jC); m=min(m,jD); m=min(m,jE); m=min(m,jF);
  return m;
}
float sdf(float3 q){
  float d=body(q);
  // (cada trozo en su variable: con llamadas una dentro de otra, el compilador de shaders se lía y no dibuja el cuerpo)
  // (v8 · cada bracito es una curva suave de tres trozos, sin codo: gordito donde sale del cuerpo y con la punta redonda, como aletas)
  float kA=capsule(q,aL,eL,ibL.x,0.2,0.16); float kB=capsule(q,eL,fL,ibL.y,0.16,0.13); float kC=capsule(q,fL,tL,ibL.z,0.13,0.115);
  float kD=capsule(q,aR,eR,ibR.x,0.2,0.16); float kE=capsule(q,eR,fR,ibR.y,0.16,0.13); float kF=capsule(q,fR,tR,ibR.z,0.13,0.115);
  // (los tres trozos se juntan sin costura y la aleta entera se funde con el cuerpo)
  float mL=min(kA,kB); mL=min(mL,kC);
  float mR=min(kD,kE); mR=min(mR,kF);
  d=smin(d,mL,0.16);
  d=smin(d,mR,0.16);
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
float sdArc(float2 p,float2 sc,float ra,float rb){p.x=abs(p.x);return ((sc.y*p.x>sc.x*p.y)?length(p-sc*ra):abs(length(p)-ra))-rb;}
float sdSeg(float2 p,float2 a,float2 b){float2 pa=p-a,ba=b-a;float hs=clamp(dot(pa,ba)/dot(ba,ba),0.0,1.0);return length(pa-ba*hs);}
// la cara (en el plano de delante del cuerpo): ojos y boca que brillan. cara = (ojos abiertos, mirar x, mirar y, risa)
float4 face(float2 f){
  float3 c=float3(0.0); float a=0.0; float aw=gPx*0.75;
  float op=cara.x*(1.0-sleep); float2 lk=cara.yz; float sm=cara.w*(1.0-sleep); float sk=cara2.x*(1.0-sleep);
  float2 g=f-float2(lk.x*0.035,lk.y*0.03);
  for(int s=0;s<2;s++){
    float sx=s==0?-1.0:1.0;
    float2 e0=g-float2(sx*0.42,0.15); float2 e=e0;
    float bl=clamp(blink,0.0,1.0);
    e.y/=max(0.12,1.0-bl*0.88);
    // sonriendo: media luna gorda (como en tu foto); riéndose, más gorda
    float2 pe=e+float2(0.0,0.06);
    float happy=sdMoon(float2(dot(pe,float2(0.298,-0.955)),dot(pe,float2(0.955,0.298))),0.182+0.03*sm,0.2,0.26)-0.014;
    // abiertos: grandes y redondos (como en tu vídeo), un poco más planos abajo
    float2 eo=e-float2(0.0,0.02); eo.y*=eo.y<0.0?1.18:0.96;
    float oval=length(eo)-0.158;
    // dormida: arco al revés
    float sl=sdArc(float2(e.x,-e.y)-float2(0.0,-0.11),float2(sin(1.05),cos(1.05)),0.14,0.022);
    float de=mix(mix(happy,oval,op),sl,sleep);
    float m=1.0-smoothstep(-aw,aw,de);
    float ov=smoothstep(0.35,0.8,op);
    // cerrados (media luna): cian que brilla; abiertos: el blanco del ojo, celeste muy claro
    float3 ec=mix(float3(1.75,3.45,3.55),float3(2.5,3.5,3.55),(1.0-smoothstep(-0.16,0.02,e.y))*(1.0-op));
    ec=mix(ec,float3(2.55,3.35,3.6),ov);
    // el iris (como en tu vídeo): turquesa, más claro abajo, con rayitas y un aro más oscuro; mira hacia donde mira ella
    // (un poco hacia dentro: así se ve el blanco por fuera)
    float2 ic=float2(lk.x*0.05-sx*0.03,0.004+lk.y*0.06);
    float2 ip=e-ic; float ir=0.14; float il=length(ip); float rr2=il/ir;
    float im=(1.0-smoothstep(ir-aw,ir+aw,il))*ov;
    float3 icl=mix(float3(0.17,0.68,1.3),float3(0.62,1.6,1.8),1.0-smoothstep(-0.8,0.25,ip.y/ir));
    icl*=0.86+0.14*sin(atan(ip.y,ip.x)*13.0+sx*1.7);
    icl=mix(icl,float3(0.07,0.3,0.9),smoothstep(0.7,0.92,rr2));
    icl=mix(icl,float3(0.03,0.11,0.42),smoothstep(0.9,1.0,rr2));
    // la pupila: grande y azul marino (no negra)
    float pmk=1.0-smoothstep(0.5*ir-aw*1.5,0.5*ir+aw*1.5,il);
    icl=mix(icl,mix(float3(0.04,0.1,0.3),float3(0.09,0.24,0.55),smoothstep(0.0,0.55*ir,length(ip+float2(0.0,0.04)))),pmk);
    ec=mix(ec,icl,im);
    // dos brillos blancos: uno grande arriba a la derecha y otro pequeño abajo a la izquierda
    float gl=min(length(ip-float2(0.04,0.05))-0.036,length(ip-float2(-0.05,-0.052))-0.017);
    ec=mix(ec,float3(3.9),(1.0-smoothstep(-aw,aw,gl))*ov);
    // el contorno de arriba, más oscuro (el párpado)
    ec=mix(ec,float3(0.04,0.12,0.7),smoothstep(-0.024,-0.006,de)*smoothstep(-0.03,0.07,eo.y)*ov*0.9);
    c+=ec*m; a=max(a,m);
    c+=float3(0.1,0.7,1.2)*exp(-max(de,0.0)/0.04)*(1.0-m)*(1.0-0.65*ov);
    // pestañitas: dos en la esquina de fuera, arriba
    float2 q1=float2(sx*cos(0.62),sin(0.62))*0.15+float2(0.0,0.025); float2 q2=float2(sx*cos(0.28),sin(0.28))*0.156+float2(0.0,0.02);
    float ld=min(sdSeg(e,q1,q1+float2(sx*cos(1.0),sin(1.0))*0.034),sdSeg(e,q2,q2+float2(sx*cos(0.62),sin(0.62))*0.03))-0.0068;
    float lm=(1.0-smoothstep(-aw,aw,ld))*ov;
    c=mix(c,float3(0.04,0.09,0.42),lm*0.9); a=max(a,lm);
    // las cejas: arquitos cian gorditos encima de los ojos abiertos; suben al mirar arriba, al pensar o al sonreír,
    // y la de un lado, con la sonrisita de lado
    float bu=0.03*max(lk.y,0.0)+0.028*think+0.012*sm+0.035*sk*step(0.0,sx);
    float bk=0.2*max(lk.y,0.0)+0.12*think;
    float2 bp=e0-float2(sx*0.012,0.235+bu); float ps=sx*bk; bp=float2(cos(ps)*bp.x-sin(ps)*bp.y,sin(ps)*bp.x+cos(ps)*bp.y);
    float bw=0.24*sin(0.5);
    float bd=sdArc(bp+float2(0.0,0.24),float2(sin(0.5),cos(0.5)),0.24,0.0)-0.029*(1.0-0.55*(bp.x/bw)*(bp.x/bw));
    float bm=(1.0-smoothstep(-aw,aw,bd))*ov*(1.0-sleep);
    c+=float3(1.45,3.05,3.4)*bm; a=max(a,bm);
    c+=float3(0.1,0.7,1.2)*exp(-max(bd,0.0)/0.03)*(1.0-bm)*ov*0.5;
  }
  // la boca: una D con las esquinas redondas, lila arriba y la lengüita cian abajo (como en tu foto); al hablar se abre;
  // mirando o pensando, una sonrisita pequeña de lado
  float2 mo=g-float2(0.035*sk,0.035-0.01*sk); float ma=0.12+0.16*sk; mo=float2(cos(ma)*mo.x+sin(ma)*mo.y,-sin(ma)*mo.x+cos(ma)*mo.y);
  float open=clamp(talk,0.0,1.0);
  float mw=mix(0.125+sm*0.03,0.085,sk); float mh=mix(0.13+open*0.085+sm*0.03,0.048,sk);
  float rc=min(0.028,mh*0.45);
  float2 mq=float2(mo.x/(mw-rc),(mo.y+rc)/(mh-rc));
  float md=max(length(mq)-1.0,mq.y)*min(mw-rc,mh-rc)-rc;
  float sl2=max(abs(mo.y+0.01)-0.012,abs(mo.x)-0.05);
  float dm=mix(md,sl2,sleep);
  float mm=1.0-smoothstep(-aw,aw,dm);
  float2 tq=(mo-float2(0.012,-mh*1.02))/float2(mw*0.78,mh*0.62);
  float tg=(length(tq)-1.0)*min(mw*0.78,mh*0.62);
  float3 mc=mix(mix(float3(1.85,1.9,3.5),float3(1.95,2.3,3.5),(1.0-smoothstep(-0.1,0.0,mo.y))),float3(2.1,3.2,3.5),1.0-smoothstep(-aw,aw,tg));
  c+=mc*mm; a=max(a,mm);
  c+=float3(0.4,0.5,1.2)*exp(-max(dm,0.0)/0.025)*0.6*(1.0-mm);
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
  if(hs>0.78){float2 o=float2(h1(hs*9.1),h1(hs*3.7))-0.5; float dd=length(fp-o*0.6);
    float tw=0.5+0.5*sin(t*(1.0+2.0*h1(hs*5.3))+hs*40.0);
    float3 sc=mix(float3(0.3,0.8,1.0),float3(0.7,0.5,1.0),step(0.86,hs));
    float sz=0.012+0.02*h1(hs*2.9);
    col+=sc*(exp(-dd*dd/(sz*sz))*2.0+exp(-dd/(sz*2.5))*0.25)*tw*(0.5+0.5*alive)*(1.0-smoothstep(0.85,1.6,length(uv)));}
  // puntos de luz alrededor, de varios tamaños
  for(int i=0;i<16;i++){float4 D=dots[i]; float2 dv=uv-D.xy; float dd2=dot(dv,dv); float s2=D.z*D.z;
    if(dd2<s2*144.0){float dd=sqrt(dd2);
      float3 dc=D.w>0.0?float3(0.25,0.85,1.0):float3(0.62,0.42,1.0);
      col+=dc*(exp(-dd2/s2)*1.6+exp(-dd/(D.z*1.8))*0.3)*abs(D.w)*(1.0-smoothstep(1.3,1.7,length(D.xy)));}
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
    if(perp>bR){dmin=(perp-1.1)*0.9;}
    else{
      float h=bR*bR-c2;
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
  {float3 oc=ro-float3(0.0,gBob,0.0); float b=dot(oc,rd); float pp=sqrt(max(dot(oc,oc)-b*b,0.0)); dmin=mix(dmin,(pp-1.1)*0.9,smoothstep(bR-0.2,bR,pp));}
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
    float occ=hit>0.5?mix(1.0,0.07,smoothstep(0.0,0.3,tr-tb)):1.0;
    float RR=1.6;
    float ds=abs(rad-RR)*comp;
        float hx=mod(ang-rph+3.1416,6.2832)-3.1416; trail=0.55+1.1*(hx<0.0?exp(hx*0.9):exp(-hx*14.0));
    float3 rcol=mix(float3(0.3,0.95,1.0),float3(0.65,0.38,1.0),smoothstep(0.2,1.0,-pl.x/RR)*0.9);
    float core=exp(-sq(ds/0.03));
    ringc+=rcol*(core*3.2+exp(-ds/0.055)*1.15+exp(-ds/0.2)*0.3)*trail*occ;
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
  col+=(float3(0.02,0.14,1.0)*exp(-max(dmin,0.0)*5.0)*0.42+float3(0.2,0.8,1.0)*exp(-max(dmin,0.0)*34.0)*1.2+float3(0.1,0.45,1.0)*exp(-max(dmin,0.0)*12.0)*0.3)*halo*(1.0+beat*0.6)*(1.0-sleep*0.5)*(1.0-smoothstep(1.15,1.7,length(uv-float2(0.0,gBob))));
  if(hit>0.5){
    float3 p=ro+rd*tb; float3 q=toLocal(p); float3 n=nrm(q);
    float3 v=-rd; v.xz=float2(rot.x*v.x+rot.y*v.z,-rot.y*v.x+rot.x*v.z); v.xy=float2(rot.z*v.x+rot.w*v.y,-rot.w*v.x+rot.z*v.y);
    float ndv=clamp(dot(n,v),0.0,1.0);
    float fres=pow(1.0-ndv,2.3);
    float edgeT=1.0-ndv;
    // por dentro: el rayo entra en la gelatina y se dobla
    float3 rr=refract(-v,n,0.8);
    float3 p0=q-n*0.02; float3 Sc=float3(1.0,0.96,0.86); float3 ea=rr/Sc; float3 eb=p0/Sc;
    float qa=dot(ea,ea); float qb=dot(ea,eb); float disc=qb*qb-qa*(dot(eb,eb)-1.0);
    float th=disc>0.0?max((-qb+sqrt(disc))/qa,0.03):0.03;
    th=max(th-sdf(p0+rr*th)*1.1,0.03);
    // el núcleo: una gota oscura algo más pequeña y más abajo; alrededor, la capa de gelatina que brilla (más gorda arriba)
    float3 cr=float3(0.64,0.64,0.58); float3 ca=rr/cr; float3 cb=(p0-float3(0.0,-0.02,0.03))/cr;
    float A=dot(ca,ca); float B=dot(ca,cb); float D=B*B-A*(dot(cb,cb)-1.0);
    float xe=D>0.0?(-B-sqrt(max(D,0.0)))/A:th;
    float shellL=clamp(xe,0.0,th);
    float xm=clamp(-B/A,0.0,th);
    // el núcleo tiene los mismos bultos que el cuerpo (más pequeño) y su borde tiembla como el agua
    float dc=body((p0+rr*xm-float3(0.0,-0.02,0.03))/0.66)/0.85+0.03*sin(q.x*6.0+t*1.2)*sin(q.y*5.0-t*0.9); float cd=dc+1.0;
    float core=1.0-smoothstep(-0.22,0.05,dc);
    float bq=body(q)/0.85; float ad=armsD(q);
    float armk=max(smoothstep(1.0,1.15,length(p0/Sc))*(1.0-smoothstep(-0.02,0.03,ad)),smoothstep(-0.1,0.1,bq-ad));
    core*=1.0-armk; shellL=mix(shellL,0.6,armk);
    // la luz no gira con ella: la normal vista desde fuera
    float3 nw=n; nw.xy=float2(rot.z*nw.x-rot.w*nw.y,rot.w*nw.x+rot.z*nw.y); nw.xz=float2(rot.x*nw.x-rot.y*nw.z,rot.y*nw.x+rot.x*nw.z);
    float up=smoothstep(-0.3,0.9,nw.y); float rt=smoothstep(-0.2,0.9,nw.x); float dn=1.0-smoothstep(-0.9,-0.3,nw.y);
    float vio=(1.0-smoothstep(-0.85,-0.1,nw.x+0.35*nw.y))*(1.0-dn*0.7);
    // colores (medidos en tu foto, de dentro afuera): el núcleo azul noche, con una luz suave en el centro;
    // la gelatina, de azul intenso a cian casi blanco en el borde, limpia (nada lechosa); violeta a la izquierda
    float3 coreC=mix(float3(0.006,0.05,0.23),float3(0.006,0.15,0.5),exp(-cd*cd*2.2));
    float e1=max(smoothstep(0.24,0.84,edgeT),0.45*armk);
    float rs=rt*(1.0-up);
    float3 sIn=mix(float3(0.07,0.17,0.85),float3(0.16,0.1,0.85),vio);
    float3 sMid=mix(mix(float3(0.7,1.45,3.2),float3(0.5,0.9,3.1),rs),float3(1.1,0.55,3.2),vio);
    float3 sOut=mix(mix(float3(1.7,3.0,3.5),float3(1.3,2.5,3.4),rs),float3(2.1,1.6,3.4),vio);
    float3 shellC=mix(sIn,sMid,smoothstep(0.0,0.6,e1));
    shellC=mix(shellC,sOut,smoothstep(0.6,1.0,e1)*(0.55+0.45*max(up,dn)));
    float sh=1.0-exp(-shellL*shellL*6.0);
    float3 c=mix(coreC+sIn*0.04*sh,shellC*(0.6+0.4*sh),1.0-core);
    // pliegues de luz por dentro (donde el rayo roza una capa de gelatina): finos
    float3 m1r=float3(0.86,0.82,0.74); float3 m1a=rr/m1r; float3 m1b=(p0-float3(-0.05,0.04,-0.03))/m1r;
    float dm1=length(m1b+m1a*clamp(-dot(m1a,m1b)/dot(m1a,m1a),0.0,th))-1.0;
    float3 m2r=float3(0.76,0.62,0.64); float3 m2a=rr/m2r; float3 m2b=(p0-float3(0.14,0.26,0.0))/m2r;
    float dm2=length(m2b+m2a*clamp(-dot(m2a,m2b)/dot(m2a,m2a),0.0,th))-1.0;
    float wob=0.015*sin(t*0.9+q.x*5.0);
    float lam=exp(-sq((dm1+wob)/0.025))*0.8*(0.4+0.6*up)+exp(-sq((dm2-wob)/0.02))*0.7*smoothstep(-0.1,0.5,q.y);
    c+=mix(float3(0.35,1.1,1.8),float3(0.9,0.6,1.8),vio)*lam*(1.0-core*0.6)*(1.0-armk);
    // pliegues finos de la gelatina (como el celofán de tu foto): líneas finas y brillantes hacia el borde, que se mueven despacio
    float f1=sin(q.x*6.0+sin(q.y*4.0+t*0.4)*1.6+q.z*3.0);
    float f2=sin(q.y*7.0-q.z*5.0+sin(q.x*5.0-t*0.3)*1.3);
    float ln=exp(-sq(f1/0.05))*0.35+exp(-sq(f2/0.045))*0.3;
    c+=mix(float3(0.5,1.5,2.4),float3(1.4,0.9,2.4),vio)*ln*smoothstep(0.25,0.8,edgeT)*(1.0-core*0.85);
    // puntitos de luz dentro de la gelatina (se ven más cerca o más lejos al girar)
    for(int i=0;i<6;i++){float3 P=inn[i].xyz-p0; float tp=clamp(dot(P,rr),0.0,th); float dd=length(P-rr*tp);
      float hid=step(xe,tp)*core;
      c+=float3(1.0,2.4,3.3)*exp(-sq(dd/0.03))*inn[i].w*1.3*(1.0-hid*0.85)*(1.0-armk);}
    // el borde: sube de golpe al final (cian arriba, a la derecha y abajo; lila a la izquierda)
    float rimR=smoothstep(0.62,0.97,edgeT);
    float3 rimC=mix(float3(1.5,3.0,3.4),float3(2.7,2.2,3.5),vio);
    c+=mix(float3(0.25,1.5,2.5),float3(1.5,0.8,2.5),vio)*rimR*rimR*(0.35+0.35*max(up,dn));
    // reflejo del «estudio» (una luz grande arriba a la izquierda y una franja a la derecha), solo en el borde
    float3 rf=reflect(rd,nw);
    float F=pow(edgeT,3.0);
    float env=smoothstep(0.3,0.8,rf.y)*smoothstep(-0.95,-0.15,rf.x)+smoothstep(0.7,0.95,rf.x)*smoothstep(-0.35,0.45,rf.y)*0.7;
    c+=float3(1.1,3.0,3.3)*env*F*0.9;
    // abajo, el labio de la gota: cian claro (la luz que entra por arriba sale por abajo)
    c+=float3(0.4,1.6,2.2)*dn*smoothstep(0.35,0.85,edgeT)*0.6*(1.0-vio);
    // brillos: uno pequeño y fuerte arriba a la derecha y uno suave azul
    float3 L=normalize(float3(0.5,0.7,-0.45)); float3 hv=normalize(L-rd);
    float nh=max(dot(nw,hv),0.0);
    c+=float3(3.2)*pow(nh,160.0)+float3(0.15,0.7,1.6)*pow(nh,24.0)*0.2;
    // vetas de luz finas que siguen el borde (como el agua en tu foto): le dan el brillo de cristal
    float2 nd=normalize(nw.xy+0.0001);
    float wv=0.035*sin(nd.x*5.0+nd.y*3.0+t*0.6)+0.02*sin(nd.y*7.0-t*0.8);
    float st1=exp(-sq((edgeT-0.7-wv)/0.016))*smoothstep(0.35,0.95,dot(nd,float2(-0.5,0.866)));
    float st2=exp(-sq((edgeT-0.83+wv*0.5)/0.014))*smoothstep(0.45,0.95,dot(nd,float2(0.956,0.292)));
    float st3=exp(-sq((edgeT-0.58-wv)/0.02))*smoothstep(0.6,0.98,dot(nd,float2(0.54,0.84)));
    float st4=exp(-sq((edgeT-0.77+wv)/0.017))*smoothstep(0.5,0.95,dot(nd,float2(-0.985,-0.17)));
    float st5=exp(-sq((edgeT-0.8-wv*0.7)/0.015))*smoothstep(0.4,0.95,dot(nd,float2(0.0,-1.0)));
    c+=float3(1.5,3.0,3.4)*(st1*0.9+st3*0.6)+float3(0.7,2.4,3.3)*(st2*0.8+st5*0.7)+float3(2.4,1.8,3.4)*st4*0.9;
    // el canto: una línea fina y muy brillante
    c+=rimC*smoothstep(0.9,0.985,edgeT)*0.9;
    c*=(1.0+beat*0.25+energy*0.06)*(1.0-sleep*0.3);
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
  float lc=max(col.r,max(col.g,col.b)); col*= (1.0-exp(-lc*1.35))/max(lc,0.0001); col=mix(col,float3(max(col.r,max(col.g,col.b))),smoothstep(4.0,7.5,lc)*0.4);
  float mx=max(col.r,max(col.g,col.b));
  alpha=max(alpha,max(mx*0.3,abub));
  return float4(col,alpha);
}
half4 main(float2 fc){
  float s=min(res.x,res.y);
  float2 uv=float2(fc.x-0.5*res.x,0.5*res.y-fc.y)/s*3.5;
  uv.y-=0.12;
  float4 o=scene(uv);
  float edge=1.0-smoothstep(0.455,0.5,length((fc-0.5*res)/min(res.x,res.y)));
  return half4(o.rgb*edge,o.a*edge);
}
"""
}

/** Lo que se va suavizando de un fotograma a otro. */
private class MascotaSt { var think = 0f; var sleep = 0f; var energy = 0f; var talkOn = 0f; var talk = 0f; var blink = 0f; var nextBlink = 2000L; var blinkAt = -1L; var t0 = 0L; var prev = 0L; var hue = 0f; var sat = 1f
    var rph = 0.0; var bph = 0.0; var sph = 0.0
    // (si la tocan: lo que hace —salta, se ríe, da una vuelta, saluda, por turnos— y desde cuándo)
    @Volatile var toque = false; var toques = 0; var forzA = -1; var forzT0 = 0.0
    // (8.4 beta 14 · lo que le piden hacer —[Mascota.haz]—: las que ya ha hecho esta)
    var pedidasVistas = Mascota.pedidas }

/**
 * Lo que el dibujo necesita y es igual en toda la mascota (el giro y el aplastón del cuerpo, los brazos, dónde están los
 * puntos de luz, las burbujas y las chispas): se calcula aquí una vez por fotograma, y no en cada punto de la pantalla.
 * (Lo mismo que hace la vista previa; en Double para que salga igual en todos los móviles.)
 */
internal class MascotaCuadro {
    val rot = FloatArray(4); val isq = FloatArray(2); val ibL = FloatArray(3); val ibR = FloatArray(3)
    val aL = FloatArray(3); val eL = FloatArray(3); val fL = FloatArray(3); val tL = FloatArray(3)
    val aR = FloatArray(3); val eR = FloatArray(3); val fR = FloatArray(3); val tR = FloatArray(3)
    val cara = FloatArray(4); val cara2 = FloatArray(4); val gel = FloatArray(4); val inn = FloatArray(24)
    val dots = FloatArray(64); val bub = FloatArray(16); val spk = FloatArray(88); val spz = FloatArray(22)
    var gBob = 0f; var gWob = 0f
    /** Hasta dónde se busca el cuerpo (más lejos si una aleta sale mucho, para que no se corte la punta). */
    var bR = 1.45f
    /** Lo que hace ahora: 0 nada · 1 saluda · 2 mira arriba · 3 salta · 4 se ríe · 5 mira a los lados · 6 da una vuelta. */
    var accion = 0

    // los toques: el último y el de antes (qué le toca, cuándo, y cómo estaba justo al tocarla: así pasa a lo nuevo sin saltos)
    private var curA = -1; private var curT0 = 0.0; private val curS = DoubleArray(NP)
    private var prevA = -1; private var prevT0 = 0.0; private val prevS = DoubleArray(NP)
    // (cuentas de cada fotograma, sin crear nada nuevo)
    private val p = DoubleArray(NP); private val q = DoubleArray(NP); private val tmpN = DoubleArray(NP); private val tmpF = DoubleArray(NP)

    /** La han tocado: a los [t0] segundos le toca hacer [a] (salta, se ríe, da una vuelta o saluda). */
    /**
     * La curva (de segundo grado) que sale de A, pasa por E a la mitad y llega a H: sus puntos a 1/3 (P) y 2/3 (Q),
     * 1/largo² de cada trozo (ib) y hasta dónde llega (para [bR]). Devuelve el nuevo «hasta dónde».
     */
    private fun curva(ax: Double, ay: Double, az: Double, ex: Double, ey: Double, ez: Double, hx: Double, hy: Double, hz: Double,
                      P: FloatArray, Q: FloatArray, ib: FloatArray, sc: Double, far0: Double): Double {
        val cx = 2 * ex - (ax + hx) / 2; val cy = 2 * ey - (ay + hy) / 2; val cz = 2 * ez - (az + hz) / 2
        val px = (4 * ax + 4 * cx + hx) / 9; val py = (4 * ay + 4 * cy + hy) / 9; val pz = (4 * az + 4 * cz + hz) / 9
        val qx = (ax + 4 * cx + 4 * hx) / 9; val qy = (ay + 4 * cy + 4 * hy) / 9; val qz = (az + 4 * cz + 4 * hz) / 9
        P[0] = px.toFloat(); P[1] = py.toFloat(); P[2] = pz.toFloat(); Q[0] = qx.toFloat(); Q[1] = qy.toFloat(); Q[2] = qz.toFloat()
        ib[0] = (1 / ((px - ax) * (px - ax) + (py - ay) * (py - ay) + (pz - az) * (pz - az))).toFloat()
        ib[1] = (1 / ((qx - px) * (qx - px) + (qy - py) * (qy - py) + (qz - pz) * (qz - pz))).toFloat()
        ib[2] = (1 / ((hx - qx) * (hx - qx) + (hy - qy) * (hy - qy) + (hz - qz) * (hz - qz))).toFloat()
        var far = far0
        far = max(far, sqrt(px * px + py * py + pz * pz) * sc + 0.16 + 0.05)
        far = max(far, sqrt(qx * qx + qy * qy + qz * qz) * sc + 0.13 + 0.05)
        far = max(far, sqrt(hx * hx + hy * hy + hz * hz) * sc + 0.115 + 0.05)
        return far
    }

    fun toca(a: Int, t0: Double, beat: Double, think: Double, sleep: Double, energy: Double, talkOn: Double) {
        val s = DoubleArray(NP)
        poseFull(t0, beat, think, sleep, energy, talkOn, s)
        pose(t0, beat, think, sleep, energy, talkOn, a, 0.0, tmpF)
        // (por qué lado del giro le queda más cerca lo nuevo)
        s[P_YAW] += 6.2832 * floor((tmpF[P_YAW] - s[P_YAW]) / 6.2832 + 0.5)
        prevA = curA; prevT0 = curT0; curS.copyInto(prevS)
        curA = a; curT0 = t0; s.copyInto(curS)
    }

    /** Qué hace sola (cada 4,5 s una cosa: la primera, saludar; luego al azar, sin repetir seguido). */
    private fun accionSola(t: Double, fzA: Int, fzT0: Double): Int {
        val k = floor(t / SLOT)
        var a = if (k <= 0.0) 1 else { var x = (h1(k * 7.31 + 3.1) * 7.0).toInt(); if (x == (h1((k - 1) * 7.31 + 3.1) * 7.0).toInt()) x = (x + 3) % 7; x }
        // (lo que le tocaba empezar mientras hacía lo de un toque, no lo hace: así al acabar no salta)
        if (fzA >= 0) { val s0 = k * SLOT; if (fzT0 < s0 && s0 < fzT0 + SLOT) a = 0 }
        return a
    }

    private fun natural(t: Double, beat: Double, think: Double, sleep: Double, energy: Double, talkOn: Double, fzA: Int, fzT0: Double, o: DoubleArray) {
        val u = t - floor(t / SLOT) * SLOT
        pose(t, beat, think, sleep, energy, talkOn, accionSola(t, fzA, fzT0), u, o)
    }

    private fun poseFull(t: Double, beat: Double, think: Double, sleep: Double, energy: Double, talkOn: Double, o: DoubleArray) {
        val a: Int; val t0: Double; val sS: DoubleArray
        if (curA >= 0 && t >= curT0) { a = curA; t0 = curT0; sS = curS }
        else if (prevA >= 0 && t >= prevT0) { a = prevA; t0 = prevT0; sS = prevS }
        else { natural(t, beat, think, sleep, energy, talkOn, -1, 0.0, o); return }
        natural(t, beat, think, sleep, energy, talkOn, a, t0, tmpN)
        val v = t - t0
        if (v >= SLOT) { tmpN.copyInto(o); return }
        // si la tocan, pasa de cómo estaba a lo que le toca poco a poco (0,3 s), sin saltos, y al acabar vuelve igual
        pose(t, beat, think, sleep, energy, talkOn, a, v, tmpF)
        val w = ss(0.0, 0.3, v) * (1.0 - ss(SLOT - 0.3, SLOT, v))
        val b = if (v < SLOT * 0.5) sS else tmpN
        val dy = if (v < SLOT * 0.5) tmpF[P_YAW] - sS[P_YAW] else wrap(tmpF[P_YAW] - tmpN[P_YAW])
        for (k in 0 until NP) o[k] = b[k] + (tmpF[k] - b[k]) * w
        o[P_YAW] = b[P_YAW] + dy * w
    }

    /** Todo lo que depende de lo que está haciendo ([a] = la acción, [u] = desde cuándo), en [o] (P_…). */
    private fun pose(t: Double, beat: Double, think: Double, sleep: Double, energy: Double, talkOn: Double, a: Int, u: Double, o: DoubleArray) {
        val alive = 1 - sleep * 0.7
        // (solo hace sus cosas cuando está tranquila: sin bailar, hablar, pensar ni dormir)
        val calm = (1 - energy) * (1 - sleep) * (1 - think) * (1 - talkOn)
        val wave = if (a == 1) env(u, 2.4) * calm else 0.0
        // (el brazo del saludo sube con un rebotito y la manita saluda desde el codo)
        val wv = if (a == 1 && u <= 2.4) (1.0 - exp(-7.0 * u) * cos(10.0 * u)) * (1.0 - ss(2.05, 2.4, u)) * calm else 0.0
        val look = if (a == 2 || a == 5) env(u, 2.6, 0.3, 0.4) * calm else 0.0
        val hop = if (a == 3 && u < 1.3) calm else 0.0
        val hopE = if (a == 3) env(u, 1.3, 0.05, 0.3) * calm else 0.0
        val gig = if (a == 4) env(u, 1.4, 0.15, 0.3) * calm else 0.0
        val spin = if (a == 6) calm * ss(0.2, 1.8, u) else 0.0
        // el saltito: se encoge, salta estirándose, cae aplastándose y tiembla como gelatina
        // (al encogerse y al caer baja un poco, para que el aplastón apoye abajo; en el aire sube los bracitos)
        var hb = 0.0; var hs = 0.0; var ha = 0.0
        if (hop > 0) {
            if (u < 0.18) { hs = 0.12 * ss(0.0, 0.18, u); hb = -0.8 * hs; ha = -0.2 * ss(0.0, 0.18, u) }
            else if (u < 0.62) {
                val x = (u - 0.18) / 0.44; val k = 1 - ss(0.18, 0.3, u); val sx = sin(PI * x)
                hs = 0.12 * k - 0.07 * sx; hb = 0.2 * sx - 0.096 * k; ha = 1.8 * sx - 0.2 * k
            }
            else { val x = u - 0.62; hs = 0.16 * exp(-x * 5.0) * sin(x * 22.0); hb = -0.8 * hs; ha = 0.35 * jig(x) }
        }
        // mirar: arriba a la derecha (2) o a un lado y al otro (5); pensando, arriba a la izquierda
        var lx = 0.0; var ly = 0.0
        if (a == 2) { lx = 0.55 * look; ly = 0.75 * look } else if (a == 5) { lx = 0.8 * sin(u * 2.4) * look; ly = 0.15 * look }
        lx = lx * (1 - think) - 0.5 * think; ly = ly * (1 - think) + 0.8 * think
        val sp = 4.0 * spin * (1.0 - spin)
        val breath = 0.022 * sin(t * 1.6) * (1 + sleep * 1.5)
        // física de agua: al subir se estira y al bajar se aplasta; tiembla al acabar un saludo o una vuelta y al reírse
        val vb = 0.07 * 1.3 * cos(t * 1.3) * alive
        var wob = -0.3 * vb + 0.03 * gig * sin(t * 18.0)
        if (a == 1) wob += 0.05 * calm * jig(u - 2.4)
        if (a == 6) wob += 0.04 * calm * jig(u - 1.8)
        // al girar, la parte de arriba se queda un poco atrás (como un flan) y luego se recoloca
        val xs = (u - 0.2) / 1.6
        var yawv = 0.14 * cos(t * 0.5) * alive + energy * 0.45 * 0.95 * PI * cos(t * 0.95 * PI) + gig * 0.08 * 18.0 * cos(t * 18.0)
        if (a == 6 && xs > 0.0 && xs < 1.0) yawv += calm * 6.2832 * 6.0 * xs * (1.0 - xs) / 1.6
        val twist = max(-0.28, min(0.28, -0.045 * yawv)) + (if (a == 6) 0.16 * calm * jig(u - 1.8) else 0.0)
        // bailando: un brazo y luego el otro, seguido (sin saltos); quieta: los bracitos se mecen despacio, como en el agua
        val sd = -sin(1.9 * PI * t)
        val idle = 0.07 * (1 - sleep) * (1 - energy)
        o[P_BOB] = 0.07 * sin(t * 1.3) * alive + beat * 0.14 - sleep * 0.05 + hb + 0.12 * sp + 0.035 * abs(sin(t * 12.0)) * gig
        o[P_SQ] = beat * 0.09 - 0.02 * sleep + breath + hs + wob
        // (la vuelta entera cuenta como nada al acabar: así no da un salto)
        o[P_YAW] = 0.28 * sin(t * 0.5) * alive + energy * 0.45 * sin(t * 1.9 * PI * 0.5) + think * 0.25 - 0.1 + gig * 0.08 * sin(t * 18.0) + lx * 0.12 + (if (u < 1.8) spin * 6.2832 else 0.0) + 0.05 * wave * sin(W * t + 1.0)
        o[P_TILT] = 0.16 + 0.06 * sin(t * 0.7) + think * 0.12 + energy * 0.12 * sd * beat - wave * 0.2 - gig * 0.05
        o[P_WOB] = 0.03 + energy * 0.03 + beat * 0.04 + gig * 0.05 + abs(hs) * 0.3 + sp * 0.03
        // los bracitos (0 = hacia fuera, más = arriba): recogidos; saluda con el izquierdo; bailando arriba y abajo;
        // pensando saca la manita a un lado; hablando acompaña con la mano
        o[P_ARML] = -0.36 + wv * (1.3 + 0.35 * sin(W * t - 0.6)) + energy * (0.55 + 0.35 * sd + 0.9 * beat * (0.7 + 0.3 * sd)) + think * 0.3 - sleep * 0.25 + gig * (0.55 + 0.25 * sin(t * 16.0)) + ha + sp * 0.8 + idle * sin(t * 1.5) + talkOn * 0.12 * sin(t * 1.7 + 2.0)
        o[P_ARMR] = -0.36 + energy * (0.55 - 0.35 * sd + 0.9 * beat * (0.7 - 0.3 * sd)) + think * 0.75 - sleep * 0.25 + gig * (0.55 + 0.25 * sin(t * 16.0 + 1.2)) + ha + sp * 0.8 + idle * sin(t * 1.5 + 2.2) + talkOn * (0.45 + 0.3 * sin(t * 2.1))
        o[P_LENL] = 0.58 + 0.08 * max(max(energy, gig), max(hopE, sp)) + 0.04 * wave - 0.08 * sleep
        o[P_LENR] = 0.58 + 0.08 * max(max(energy, think), max(max(gig, hopE), sp)) - 0.08 * sleep + 0.03 * talkOn
        // lo que dobla la manita además (saludando, pensando, hablando, meciéndose)
        o[P_XL] = wv * (0.15 + 0.3 * sin(W * t - 1.4)) + 1.3 * idle * sin(t * 1.5 - 0.9)
        o[P_XR] = think * 1.1 + talkOn * 0.3 * sin(t * 3.3 + 0.5) + 1.3 * idle * sin(t * 1.5 + 1.3)
        o[P_OP] = max(look, max(think, talkOn * (1 - energy))); o[P_LX] = lx; o[P_LY] = ly
        o[P_SMILE] = max(max(gig, 0.6 * energy), max(max(0.5 * wave, 0.7 * hopE), sp))
        o[P_SK] = max(look, think); o[P_TWIST] = twist
        o[P_RIP] = 0.003 + 0.007 * beat + 0.003 * energy + 0.05 * abs(hs)
    }

    fun calcula(t: Double, beat: Double, think: Double, sleep: Double, energy: Double, talkOn: Double, bph: Double, sph: Double) {
        val alive = 1 - sleep * 0.7
        poseFull(t, beat, think, sleep, energy, talkOn, p)
        // (dónde estaban los brazos hace un momento: la manita va detrás, como gelatina)
        poseFull(t - DL, beat, think, sleep, energy, talkOn, q)
        accion = if (curA >= 0 && t >= curT0 && t < curT0 + SLOT) curA else accionSola(t, curA, curT0)
        // (si la tocas, tiembla como gelatina enseguida; si la tocas otra vez, se suman)
        var poke = 0.0; var rp = 0.0
        if (curA >= 0) { val v = t - curT0; if (v >= 0.0 && v < SLOT) { poke += 0.09 * jig(v); rp += 0.012 * exp(-v * 2.5) } }
        if (prevA >= 0) { val v = t - prevT0; if (v >= 0.0 && v < SLOT) { poke += 0.09 * jig(v); rp += 0.012 * exp(-v * 2.5) } }
        val rest = -0.2 - 0.15 * sleep
        gBob = p[P_BOB].toFloat()
        val gSq = p[P_SQ] + poke
        val gYaw = p[P_YAW]; val gTilt = p[P_TILT]
        gWob = p[P_WOB].toFloat()
        val gArmL = p[P_ARML]; val gArmR = p[P_ARMR]; val gLenL = p[P_LENL]; val gLenR = p[P_LENR]
        val gForL = p[P_ARML] + LAG * (q[P_ARML] - p[P_ARML]) + rest + p[P_XL]
        val gForR = p[P_ARMR] + LAG * (q[P_ARMR] - p[P_ARMR]) + rest + p[P_XR]
        cara[0] = p[P_OP].toFloat(); cara[1] = p[P_LX].toFloat(); cara[2] = p[P_LY].toFloat(); cara[3] = p[P_SMILE].toFloat()
        // la sonrisita de lado (mirando o pensando); y la gelatina: el giro de flan, las ondas de la piel y por dónde van
        cara2[0] = p[P_SK].toFloat()
        gel[0] = p[P_TWIST].toFloat(); gel[1] = (p[P_RIP] + rp).toFloat(); gel[2] = ((t * 4.5) % (2 * PI)).toFloat()
        rot[0] = cos(gYaw).toFloat(); rot[1] = sin(gYaw).toFloat(); rot[2] = cos(gTilt).toFloat(); rot[3] = sin(gTilt).toFloat()
        isq[0] = (1 / (1 + gSq * 0.7)).toFloat(); isq[1] = (1 / (1 - gSq)).toFloat()
        // los bracitos (aletas, como en tu vídeo): hombro, mitad y punta
        val aLx = -0.78; val aLy = -0.1; val aLz = 0.1
        var l1 = gLenL * 0.52; var l2 = gLenL * 0.48
        val eLx = aLx - l1 * cos(gArmL); val eLy = aLy + l1 * sin(gArmL); val eLz = aLz + l1 * 0.15
        val tLx = eLx - l2 * cos(gForL); val tLy = eLy + l2 * sin(gForL); val tLz = eLz + l2 * 0.15
        val aRx = 0.8; val aRy = -0.08; val aRz = 0.1
        l1 = gLenR * 0.52; l2 = gLenR * 0.48
        val eRx = aRx + l1 * cos(gArmR); val eRy = aRy + l1 * sin(gArmR); val eRz = aRz + l1 * 0.15
        val tRx = eRx + l2 * cos(gForR); val tRy = eRy + l2 * sin(gForR); val tRz = eRz + l2 * 0.15
        aL[0] = aLx.toFloat(); aL[1] = aLy.toFloat(); aL[2] = aLz.toFloat()
        aR[0] = aRx.toFloat(); aR[1] = aRy.toFloat(); aR[2] = aRz.toFloat()
        tL[0] = tLx.toFloat(); tL[1] = tLy.toFloat(); tL[2] = tLz.toFloat()
        tR[0] = tRx.toFloat(); tR[1] = tRy.toFloat(); tR[2] = tRz.toFloat()
        // (sin codo: una curva suave que sale del hombro, pasa por la mitad y llega a la punta, en tres trozos)
        val sc = max(1 + 0.7 * gSq, 1 - gSq); var far = 1.45
        far = curva(aLx, aLy, aLz, eLx, eLy, eLz, tLx, tLy, tLz, eL, fL, ibL, sc, far)
        far = curva(aRx, aRy, aRz, eRx, eRy, eRz, tRx, tRy, tRz, eR, fR, ibR, sc, far)
        bR = far.toFloat()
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
            val am = (0.6 + 0.4 * sin(t * 3 + fi * 2)) * (0.35 + 0.65 * energy + 0.3 * think)
            val lam = (9.0 - wz) / 9.0
            spk[i * 4] = (wx / lam).toFloat(); spk[i * 4 + 1] = (wy / lam).toFloat(); spk[i * 4 + 2] = ((0.012 + 0.012 * h1(fi * 2.3)) / lam).toFloat()
            spk[i * 4 + 3] = (if (h1(fi * 4.4) >= 0.7) -am else am).toFloat()
            spz[i] = sqrt(wx * wx + wy * wy + (wz - 9.0) * (wz - 9.0)).toFloat()
        }
        // los puntitos de luz de dentro de la gelatina: suben despacio por los lados (no delante de la cara)
        for (i in 0 until 6) {
            val fi = i.toDouble()
            var fr = (h1(fi * 4.3 + 0.7) + t * 0.035 * (1.0 + h1(fi * 2.9))) % 1.0; if (fr < 0) fr += 1.0
            val y = -0.75 + 1.45 * fr; val rad = 0.78 + 0.1 * h1(fi * 6.1); val rxy = sqrt(max(rad * rad - y * y, 0.0))
            val an = h1(fi * 8.3) * 6.2832 + t * 0.05 * (if (i % 2 == 0) 1.0 else -1.0)
            inn[i * 4] = (cos(an) * rxy).toFloat(); inn[i * 4 + 1] = (y - 0.05).toFloat(); inn[i * 4 + 2] = (min(sin(an) * rxy * 0.86, 0.35) + 0.02).toFloat()
            inn[i * 4 + 3] = ((0.3 + 0.4 * h1(fi * 3.3)) * sin(PI * fr) * (0.5 + 0.5 * alive)).toFloat()
        }
    }

    companion object {
        fun h1(n: Double): Double { val x = sin(n * 127.1) * 43758.5453; return x - floor(x) }
        fun ss(a: Double, b: Double, x: Double): Double { val k = ((x - a) / (b - a)).coerceIn(0.0, 1.0); return k * k * (3 - 2 * k) }
        /** Sube en [a] segundos, baja en [b] y dura [d]. */
        fun env(u: Double, d: Double, a: Double = 0.25, b: Double = 0.35): Double = if (u in 0.0..d) ss(0.0, a, u) * (1 - ss(d - b, d, u)) else 0.0
        const val SLOT = 4.5
        /** La manita va 0,1 s detrás del brazo (y se pasa un poco); lo rápido que saluda con la manita. */
        const val DL = 0.1; const val LAG = 1.25; const val W = 12.0
        // lo que sale de una pose (en este orden)
        const val P_BOB = 0; const val P_SQ = 1; const val P_YAW = 2; const val P_TILT = 3; const val P_WOB = 4; const val P_ARML = 5; const val P_ARMR = 6
        const val P_LENL = 7; const val P_LENR = 8; const val P_XL = 9; const val P_XR = 10; const val P_OP = 11; const val P_LX = 12; const val P_LY = 13
        const val P_SMILE = 14; const val P_SK = 15; const val P_TWIST = 16; const val P_RIP = 17; const val NP = 18
        /** Un giro, por el camino corto. */
        fun wrap(x: Double): Double = x - 6.2832 * floor(x / 6.2832 + 0.5)
        /** El temblor de la gelatina después de un golpe: va y viene y se calma. */
        fun jig(x: Double): Double = if (x >= 0.0) exp(-x * 4.0) * sin(x * 17.0) else 0.0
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

/** Nova, con cuerpo y animada (tamaño: lo que mide de lado; [toque]: si reacciona al tocarla; [activa]: si se ve, porque si algo la tapa se queda quieta y no gasta). */
@Composable
internal fun NovaMascota(tam: Dp, modifier: Modifier = Modifier, toque: Boolean = false, activa: () -> Boolean = { true }) {
    val shader = remember {
        if (Build.VERSION.SDK_INT >= 33 && !Nativo.lite()) try { android.graphics.RuntimeShader(Mascota.AGSL).also { Mascota.conShader = true } }
        catch (e: Throwable) { Mascota.shaderErr = (e.message ?: e.toString()).take(300); Mascota.conShader = false; Nativo.note("mascota: shader: ${Mascota.shaderErr}"); null }
        else null
    }
    val st = remember { MascotaSt() }
    val cu = remember { MascotaCuadro() }
    var tick by remember { mutableLongStateOf(0L) }
    // (a 60 fotogramas por segundo si el móvil va sobrado —más fluida—; si no, a 30; dormida o con «animaciones ligeras», a 15)
    val lento = remember { Nativo.lite() || Nativo.reduceMotion() }
    val act by rememberUpdatedState(activa)
    // (si el móvil va tan justo que los fotogramas tardan mucho —un móvil sin tarjeta gráfica que la ayude, como el emulador de
    //  las pruebas—, casi quieta: un fotograma cada 3 s. Lo aprendido vale para todas: la del reproductor o la de Remix ya empiezan
    //  sabiéndolo, sin gastar de más los primeros fotogramas)
    LaunchedEffect(Unit) {
        var prev = 0L; var carga = Mascota.carga; var espera = 0L; var rapida = false; var n = 0; var t1 = 0L
        while (true) {
            if (!act()) { prev = 0L; delay(400); continue }
            withFrameNanos { tick = it / 1_000_000L }
            // (lo que tarda de más cada fotograma, sin contar la espera)
            if (prev > 0L) { carga = carga * 0.85f + max(0L, tick - prev - espera) * 0.15f; Mascota.carga = carga }
            prev = tick
            // (cuántos fotogramas por segundo salen de verdad)
            n++; if (tick - t1 >= 2000L) { if (t1 > 0L) Mascota.fps = Math.round(n * 1000f / (tick - t1)); n = 0; t1 = tick }
            if (carga < 9f) rapida = true else if (carga > 15f) rapida = false
            espera = when { carga > 300f -> 3000L; carga > 120f -> 400L; carga > 45f || lento || st.sleep > 0.8f -> 60L; rapida -> 10L; else -> 28L }
            delay(espera)
        }
    }
    val tocar = if (toque) Modifier.pointerInput(Unit) { detectTapGestures { Mascota.toque(); st.toque = true } } else Modifier
    Canvas(modifier.size(tam).then(tocar).semantics { contentDescription = "Nova" }) {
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
        st.talkOn += ((if (m == "habla") 1f else 0f) - st.talkOn) * k
        val beat = Mascota.golpe(SystemClock.uptimeMillis(), m == "baila")
        // (la han tocado: salta, se ríe, da una vuelta o saluda, por turnos; pasa a eso desde como estaba, sin saltos)
        if (st.toque || (toque && Mascota.toquePendiente)) {
            st.toque = false; Mascota.toquePendiente = false; st.forzA = TOQUES[st.toques % TOQUES.size]; st.toques++; st.forzT0 = (now - st.t0) / 1000.0
            cu.toca(st.forzA, st.forzT0, beat.toDouble(), st.think.toDouble(), st.sleep.toDouble(), st.energy.toDouble(), st.talkOn.toDouble())
        }
        // (8.4 beta 14 · lo que le piden hacer: igual que un toque, pero lo que se pide)
        if (Mascota.pedidas != st.pedidasVistas) {
            st.pedidasVistas = Mascota.pedidas
            st.forzA = Mascota.pedida; st.forzT0 = (now - st.t0) / 1000.0
            cu.toca(st.forzA, st.forzT0, beat.toDouble(), st.think.toDouble(), st.sleep.toDouble(), st.energy.toDouble(), st.talkOn.toDouble())
        }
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
            cu.calcula((now - st.t0) / 1000.0, beat.toDouble(), st.think.toDouble(), st.sleep.toDouble(), st.energy.toDouble(), st.talkOn.toDouble(), st.bph, st.sph)
            if (toque) { val ts = (now - st.t0) / 1000.0; Mascota.accion = cu.accion; Mascota.tocada = st.forzA >= 0 && ts >= st.forzT0 && ts < st.forzT0 + MascotaCuadro.SLOT }
            shader.setFloatUniform("gBob", cu.gBob); shader.setFloatUniform("gWob", cu.gWob); shader.setFloatUniform("rph", st.rph.toFloat())
            shader.setFloatUniform("rot", cu.rot); shader.setFloatUniform("isq", cu.isq); shader.setFloatUniform("bR", cu.bR)
            shader.setFloatUniform("ibL", cu.ibL); shader.setFloatUniform("ibR", cu.ibR)
            shader.setFloatUniform("aL", cu.aL); shader.setFloatUniform("eL", cu.eL); shader.setFloatUniform("fL", cu.fL); shader.setFloatUniform("tL", cu.tL)
            shader.setFloatUniform("aR", cu.aR); shader.setFloatUniform("eR", cu.eR); shader.setFloatUniform("fR", cu.fR); shader.setFloatUniform("tR", cu.tR)
            shader.setFloatUniform("dots", cu.dots); shader.setFloatUniform("bub", cu.bub); shader.setFloatUniform("spk", cu.spk); shader.setFloatUniform("spz", cu.spz)
            shader.setFloatUniform("cara", cu.cara); shader.setFloatUniform("cara2", cu.cara2); shader.setFloatUniform("gel", cu.gel); shader.setFloatUniform("inn", cu.inn)
            shader.setFloatUniform("gPx", 3.5f / min(size.width, size.height))
            drawRect(ShaderBrush(shader))
        } else mascotaSencilla(t, beat, st)
    }
}

/** Lo que hace cuando la tocan, por turnos: salta, se ríe, da una vuelta, saluda. */
private val TOQUES = intArrayOf(3, 4, 6, 1)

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
