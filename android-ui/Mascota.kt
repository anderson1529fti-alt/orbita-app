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
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Mascota Nova: Nova con cuerpo. Una burbuja de gelatina azul, translúcida, con su anillo de planeta, sus ojos
 * sonrientes, burbujas y luces alrededor (de la imagen que hizo Anderson).
 *
 * Se dibuja en vivo con un shader (AGSL, Android 13 o más; en móviles más viejos o con «animaciones ligeras», una versión
 * sencilla con formas). Cambia según lo que pasa: feliz (respira, flota y parpadea), baila al golpe de lo que suena,
 * habla cuando habla Nova, piensa mientras hace un remix, una mezcla o saca una letra, y se duerme tras un minuto sin nada.
 */
internal object Mascota {
    /** (lee [Ver.n] para que lo que la enseña se rehaga al encenderla o apagarla en Ajustes) */
    fun on(): Boolean { @Suppress("UNUSED_VARIABLE") val v = Ver.n; return Prefs.bool("mascota", true) }
    // (para las pruebas y el diagnóstico)
    @Volatile var shaderErr = ""; @Volatile var conShader = false; @Volatile var fotogramas = 0L; @Volatile var ultModo = ""; @Volatile var golpes = 0; @Volatile var carga = 0f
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

    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "mascota" -> Ajustes.set("mascota", o.optBoolean("on", true))
            "mascotaModo" -> forzado = o.optString("m", "")
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject = JSONObject().put("on", on()).put("shader", conShader).put("err", shaderErr).put("fotogramas", fotogramas).put("modo", ultModo).put("golpes", golpes).put("carga", Math.round(carga))

    /** El dibujo (de la vista previa de la mascota, el mismo; fondo transparente). */
    const val AGSL = """
uniform float2 res;uniform float t;uniform float beat;uniform float talk;uniform float blink;uniform float think;uniform float sleep;uniform float energy;
float h1(float n){return fract(sin(n*127.1)*43758.5453);}
float3 tone(float3 c){return 1.0-exp(-c*1.15);}
// la forma de gelatina: radio según el ángulo
float rad(float a,float tt){return 0.27*(1.0+0.055*sin(3.0*a+tt*0.8)+0.035*sin(5.0*a-tt*1.1+1.7)+0.03*sin(2.0*a+0.6+tt*0.35));}
float3 ringCol(float a){return mix(float3(0.25,0.95,1.0),float3(0.62,0.35,1.0),0.5+0.5*sin(a*1.0+1.2));}
half4 main(float2 fc){
  float2 uv=float2(fc.x-0.5*res.x,0.5*res.y-fc.y)/res.y/0.8;
  float tt=t;
  // fondo: azul noche
  float3 col=float3(0.0); float bodyA=0.0;
  // flota y bota
  float fl=0.018*sin(tt*1.3)*(1.0-sleep*0.6);
  float sq=beat*0.07;
  float2 c=float2(0.0,0.03+fl-beat*0.02);
  float2 q=uv-c;
  q.x/=1.0+sq*0.8; q.y/=1.0-sq;
  float breath=1.0+0.015*sin(tt*(1.6-sleep*0.8));
  q/=breath;
  // inclinación (como en la imagen) y un vaivén suave
  float ang=-0.12+0.05*sin(tt*0.7)+think*0.08;
  float2x2 R=float2x2(cos(ang),-sin(ang),sin(ang),cos(ang));
  float2 b=R*q;
  float a=atan(b.y,b.x);
  float r=rad(a,tt);
  float d=length(b)-r;
  // el anillo (elipse inclinada)
  float ra=-0.26+0.04*sin(tt*0.5);
  float2x2 RR=float2x2(cos(ra),-sin(ra),sin(ra),cos(ra));
  float2 rq=RR*q; float2 re=float2(rq.x,rq.y/0.27);
  float rl=length(re); float rd=abs(rl-0.47);
  float rang=atan(re.y,re.x);
  float front=step(re.y,0.0);
  float rw=0.010+0.004*beat;
  float ring=exp(-pow(rd/rw,2.0)*1.2)*1.1+exp(-rd*38.0)*0.35;
  float spark=pow(max(0.0,cos(rang-tt*1.4)),40.0)*2.0+pow(max(0.0,cos(rang+tt*0.9+2.0)),60.0)*1.2;
  float3 rcol=ringCol(rang+tt*0.3)*(ring*(0.9+energy*0.5))+float3(0.8,1.0,1.0)*spark*ring;
  // partículas de luz
  for(int i=0;i<16;i++){
    float fi=float(i);
    float2 pp=float2(h1(fi)*1.6-0.8,h1(fi+9.3)*1.4-0.62);
    pp+=0.012*float2(sin(tt*0.6+fi),cos(tt*0.5+fi*1.7));
    float tw=0.55+0.45*sin(tt*(1.0+h1(fi+3.1)*2.0)+fi*2.3);
    float s=0.0035+0.004*h1(fi+5.7);
    float dd=length(uv-pp);
    float3 pc=mix(float3(0.3,0.8,1.0),float3(0.65,0.45,1.0),step(0.7,h1(fi+1.9)));
    col+=pc*(exp(-dd*dd/(s*s))*1.8+exp(-dd/(s*4.0))*0.2)*tw*(1.0-sleep*0.5);
  }
  // burbujas alrededor
  for(int i=0;i<5;i++){
    float fi=float(i);
    float an=fi*1.37+tt*(0.08+0.03*fi)*(1.0-sleep*0.7);
    float2 bp=float2(cos(an)*(0.52+0.06*sin(fi)),sin(an*1.3)*0.30+0.02)+float2(0.0,beat*0.015*sin(fi*3.0));
    float br=0.028+0.018*h1(fi+11.0);
    float2 bq=uv-bp; float bl=length(bq)/br;
    if(bl<1.25){
      float inb=1.0-smoothstep(0.96,1.0,bl);
      float rim=smoothstep(0.55,1.0,bl)*inb;
      float3 bc=mix(float3(0.25,0.7,1.0),float3(0.75,0.4,1.0),0.5+0.5*bq.x/br);
      float hl=exp(-pow(length(bq/br-float2(-0.35,0.4))/0.18,2.0));
      col=mix(col,col*0.8+bc*0.12,inb);
      col+=bc*rim*0.9+float3(1.0)*hl*0.8*inb+bc*exp(-max(bl-1.0,0.0)*10.0)*0.12;
    }
  }
  // el reflejo de luz en el suelo
  float2 fq=uv-float2(0.0,-0.43); fq.y*=7.0;
  col+=float3(0.12,0.22,1.0)*exp(-dot(fq,fq)*14.0)*(0.9-fl*8.0+beat*0.4)*(1.0-sleep*0.5);
  // el anillo de atrás (detrás del cuerpo)
  col+=rcol*(1.0-front)*0.85;
  // halo del cuerpo
  col+=float3(0.12,0.3,1.0)*exp(-max(d,0.0)*11.0)*0.95*(1.0-sleep*0.45)+float3(0.3,0.8,1.0)*exp(-max(d,0.0)*60.0)*0.35;
  // el cuerpo: gelatina translúcida con volumen
  if(d<0.004){
    float2 nn=b/r; float l2=min(dot(nn,nn),1.0);
    float3 n=normalize(float3(nn,sqrt(1.0-l2)));
    float fres=pow(1.0-n.z,3.0);
    float3 L=normalize(float3(-0.5,0.65,0.6));
    float dif=max(dot(n,L),0.0);
    float3 deep=float3(0.015,0.02,0.32); float3 mid=float3(0.06,0.16,0.9); float3 rimc=float3(0.6,1.05,1.3); float3 vio=float3(0.6,0.35,1.2);
    float3 body=mix(deep,mid,0.2+0.55*dif);
    // luz por dentro (como agua que se mueve)
    float sw=sin(b.x*14.0+tt*0.9+sin(b.y*11.0-tt*0.7)*1.6)*sin(b.y*12.0-tt*0.6+sin(b.x*9.0+tt)*1.2);
    body+=float3(0.08,0.25,0.9)*smoothstep(0.35,1.0,sw)*0.3*(1.0-fres);
    body=mix(body,rimc,fres*0.9);
    body+=float3(0.2,0.6,1.0)*pow(1.0-n.z,1.4)*0.45;
    body=mix(body,vio,smoothstep(0.2,0.9,-b.x/r-b.y/r*0.6)*fres*0.6);
    // brillo de arriba a la izquierda
    float3 H=normalize(L+float3(0.0,0.0,1.0));
    float sp=pow(max(dot(n,H),0.0),60.0);
    float arc=exp(-pow((length(b-float2(-0.02,0.03))-r*0.78)/0.012,2.0))*smoothstep(0.1,0.6,dot(normalize(b),normalize(float2(-0.4,1.0))));
    body+=float3(0.85,0.95,1.0)*(sp*0.7+arc*0.4);
    body*=(1.0-sleep*0.35)*(1.0+beat*0.25+energy*0.1);
    // la cara
    float2 f=b-float2(0.0,0.0);
    float eyeY=0.04+think*0.02; float eyeX=0.092;
    float lookX=think*0.02;
    float3 face=float3(0.0); float faceA=0.0;
    for(int k=0;k<2;k++){
      float sx=k==0?-1.0:1.0;
      float2 e=f-float2(sx*eyeX+lookX,eyeY);
      // feliz: arco sonriente (como un arcoíris); pensando: un punto; durmiendo: arco hacia abajo
      float bl=clamp(blink,0.0,1.0);
      float2 ea=e; ea.y/=max(0.12,1.0-bl*0.85);
      // (luna creciente: un círculo menos el mismo un poco más abajo)
      float arcH=max(length(ea)-0.043,-(length(ea+float2(0.0,0.026))-0.047));
      float arcS=abs(length(e-float2(0.0,0.03))-0.036)-0.007;
      arcS=max(arcS,e.y-0.012);
      float dot2=length(e*float2(1.0,0.85))-0.020*(1.0-bl*0.8);
      float de=mix(mix(arcH,dot2,think),arcS,sleep);
      float m=1.0-smoothstep(-0.002,0.003,de);
      face+=float3(0.75,1.15,1.25)*m; faceA=max(faceA,m);
      face+=float3(0.3,0.85,1.0)*exp(-max(de,0.0)*70.0)*0.5;
    }
    // la boca: sonrisa pequeña; abierta al hablar; una «o» al pensar
    float2 mo=f-float2(lookX*0.6,-0.03+think*0.005);
    float open=clamp(talk,0.0,1.0);
    float2 mq=mo; mq.y/=0.55+open*0.9;
    float smile=max(length(mq)-0.034,mq.y-0.006);
    float oo=length(mo*float2(1.0,0.9))-0.011;
    float sl=max(abs(mo.y)-0.003,abs(mo.x)-0.012);
    float dm=mix(mix(smile,oo,think),sl,sleep);
    float mm=1.0-smoothstep(-0.002,0.003,dm);
    float3 mcol=mix(float3(0.75,1.05,1.2),float3(1.1,0.65,1.15),smoothstep(-0.006,-0.026,mo.y));
    face+=mcol*mm*0.95; faceA=max(faceA,mm);
    body=mix(body,face,faceA*0.92)+face*0.15;
    float edge=1.0-smoothstep(-0.004,0.004,d);
    col=mix(col,body,edge*0.94); bodyA=edge*0.96;
  }
  // el anillo de delante
  col+=rcol*front;
  // zzz al dormir
  if(sleep>0.01){
    for(int i=0;i<3;i++){
      float fi=float(i); float ph=fract(tt*0.22+fi/3.0);
      float2 zp=float2(0.26+ph*0.12+0.02*sin(tt+fi),0.2+ph*0.3);
      float2 z=(uv-zp)/(0.022+ph*0.02);
      float zd=min(min(abs(z.y-0.8),abs(z.y+0.8)),abs(z.x-z.y));
      zd=max(zd,abs(z.x)-0.8); zd=max(zd,abs(z.y)-0.9);
      col+=float3(0.6,0.8,1.0)*(1.0-smoothstep(0.1,0.28,zd))*sin(ph*3.1416)*sleep*0.8;
    }
  }
  float3 o=tone(col*1.05); float alp=max(clamp(max(max(o.r,o.g),o.b)*1.15,0.0,1.0),bodyA);
  return half4(min(o,float3(alp)),alp);
}
"""
}

/** Lo que se va suavizando de un fotograma a otro. */
private class MascotaSt { var think = 0f; var sleep = 0f; var energy = 0f; var talk = 0f; var blink = 0f; var nextBlink = 2000L; var blinkAt = -1L; var t0 = 0L }

/** Nova, con cuerpo y animada (tamaño: lo que mide de lado; [activa]: si se ve, porque si algo la tapa se queda quieta y no gasta). */
@Composable
internal fun NovaMascota(tam: Dp, modifier: Modifier = Modifier, activa: () -> Boolean = { true }) {
    val shader = remember {
        if (Build.VERSION.SDK_INT >= 33 && !Nativo.lite()) try { android.graphics.RuntimeShader(Mascota.AGSL).also { Mascota.conShader = true } }
        catch (e: Throwable) { Mascota.shaderErr = (e.message ?: e.toString()).take(300); Mascota.conShader = false; Nativo.note("mascota: shader: ${Mascota.shaderErr}"); null }
        else null
    }
    val st = remember { MascotaSt() }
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
            espera = when { carga > 120f -> 250L; lento || st.sleep > 0.8f -> 60L; else -> 28L }
            delay(espera)
        }
    }
    Canvas(modifier.size(tam).semantics { contentDescription = "Nova" }) {
        val now = tick
        if (now == 0L) return@Canvas
        if (st.t0 == 0L) st.t0 = now
        val t = (now - st.t0) / 1000f
        val m = Mascota.modo(SystemClock.uptimeMillis()); Mascota.ultModo = m; Mascota.fotogramas++
        val k = 0.12f
        st.think += ((if (m == "piensa") 1f else 0f) - st.think) * k
        st.sleep += ((if (m == "duerme") 1f else 0f) - st.sleep) * k * 0.5f
        st.energy += ((if (m == "baila") 1f else 0f) - st.energy) * k
        val beat = Mascota.golpe(SystemClock.uptimeMillis(), m == "baila")
        val ta = if (m == "habla") max(0f, sin(t * 13f) * 0.6f + sin(t * 7.3f) * 0.4f) * (if (sin(t * 1.7f) > -0.6f) 1f else 0f) else 0f
        st.talk += (ta - st.talk) * 0.45f
        if (now > st.t0 + st.nextBlink) { st.blinkAt = now; st.nextBlink = (now - st.t0) + 2200L + (Math.random() * 2500).toLong() }
        val bt = if (st.blinkAt > 0) (now - st.blinkAt) / 160f else 9f
        st.blink = if (m == "duerme") 0f else if (bt < 1f) sin(bt * PI.toFloat()) else 0f
        if (shader != null) {
            shader.setFloatUniform("res", size.width, size.height)
            shader.setFloatUniform("t", t); shader.setFloatUniform("beat", beat); shader.setFloatUniform("talk", st.talk)
            shader.setFloatUniform("blink", st.blink); shader.setFloatUniform("think", st.think); shader.setFloatUniform("sleep", st.sleep)
            shader.setFloatUniform("energy", st.energy)
            drawRect(ShaderBrush(shader))
        } else mascotaSencilla(t, beat, st)
    }
}

/** Sin shader (Android 12 o menos, o animaciones ligeras): la misma Nova con formas sencillas. */
private fun DrawScope.mascotaSencilla(t: Float, beat: Float, st: MascotaSt) {
    val w = size.minDimension; val c = Offset(size.width / 2f, size.height / 2f - w * (0.03f + 0.015f * sin(t * 1.3f) - beat * 0.02f))
    val r = w * 0.216f * (1f + 0.015f * sin(t * 1.6f)) * (1f + beat * 0.04f)
    val dim = 1f - st.sleep * 0.35f
    // el halo y la luz del suelo
    drawCircle(Brush.radialGradient(listOf(Color(0xFF2F5BFF).copy(alpha = .45f * dim), Color.Transparent), c, r * 2.1f), r * 2.1f, c)
    drawOval(Brush.radialGradient(listOf(Color(0xFF2A4BFF).copy(alpha = .5f * dim), Color.Transparent), Offset(size.width / 2f, size.height * 0.84f), w * 0.3f),
        Offset(size.width / 2f - w * 0.3f, size.height * 0.84f - w * 0.035f), Size(w * 0.6f, w * 0.07f))
    val ring = Brush.linearGradient(listOf(Color(0xFF55F0FF), Color(0xFF9B5CFF), Color(0xFF55F0FF)), Offset(c.x - w * 0.4f, c.y), Offset(c.x + w * 0.4f, c.y))
    val rw = w * 0.76f; val rh = rw * 0.27f
    // anillo de atrás, cuerpo, anillo de delante
    rotate(-15f, c) { drawArc(ring, 180f, 180f, false, Offset(c.x - rw / 2, c.y - rh / 2), Size(rw, rh), style = Stroke(w * 0.012f), alpha = .8f * dim) }
    drawCircle(Brush.radialGradient(listOf(Color(0xFF1030D0), Color(0xFF0A1580), Color(0xFF6FE8FF)), Offset(c.x - r * 0.25f, c.y + r * 0.2f), r * 1.15f), r, c, alpha = dim)
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent), Offset(c.x - r * 0.4f, c.y - r * 0.45f), r * 0.45f), r * 0.45f, Offset(c.x - r * 0.4f, c.y - r * 0.45f))
    rotate(-15f, c) { drawArc(ring, 0f, 180f, false, Offset(c.x - rw / 2, c.y - rh / 2), Size(rw, rh), style = Stroke(w * 0.012f), alpha = dim) }
    // la cara
    val face = Color(0xFFBFF6FF)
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
    else drawArc(Color(0xFFE6B8FF), 0f, 180f, true, Offset(mc.x - r * 0.15f, mc.y - r * 0.12f), Size(r * 0.3f, r * (0.24f + st.talk * 0.25f)))
}
