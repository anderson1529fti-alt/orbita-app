package __PACKAGE__

/**
 * 8.4 beta 16 · Mascota Nova v9: los dibujos (GLSL ES 3.00). Son los mismos en la app (OpenGL ES 3.0) y en la vista
 * previa (WebGL2). Todo se calcula aquí: ni fotos ni modelos de fuera.
 *
 * `P` son los números de cada fotograma: los pone [MascotaNucleo] (los nombres, en [Pn]).
 */
internal object MascotaShaders {
    /** Lo que llevan todos: los números del fotograma y la cámara. */
    const val CAB = """#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
uniform vec4 P[64];
#define ESCX P[0].x
#define ESCY P[0].y
#define PIX P[0].z
#define RES .15
#define CLARO P[0].w
#define T P[1].x
#define PULSO P[1].y
#define ENERGIA P[1].z
#define GRAVES P[1].w
#define MEDIOS P[2].x
#define AGUDOS P[2].y
#define CAJA P[2].z
#define VOZ P[2].w
#define POS P[3].xyz
#define TAM P[3].w
#define SQ P[7].x
#define CURX P[7].y
#define CURZ P[7].z
#define TORCER P[7].w
#define LAG P[8].xyz
#define CAPAS P[9]
#define MECE P[40].zw
#define DORMIDA P[32].w
#define CAM 7.5
vec4 camara(vec3 p){ float w=(CAM-p.z)/CAM; return vec4(p.x*ESCX,p.y*ESCY,-p.z*.22*w,w); }
// el color de la portada: girar el tono (y quitar color) sin tocar los blancos; P[47].yzw lo calcula el núcleo
vec3 suTono(vec3 c){ return max(vec3(dot(P[47].yzw,c),dot(P[47].yzw,c.gbr),dot(P[47].yzw,c.brg)),0.); }
// (a oscuras, P[35].w: solo se le ven los ojos)
vec3 tono(vec3 c){ return suTono(c)*(1.-P[35].w); }
// en un fondo claro la luz no se ve: cada color pasa a ser su tinta, honda y viva (lo casi blanco, azul de Nova)
vec3 tinte(vec3 c){ float m=min(c.r,min(c.g,c.b)); c=mix(c,vec3(.10,.42,1.),smoothstep(.45,.85,m)); m=min(c.r,min(c.g,c.b)); c-=m*.85; c/=max(max(c.r,max(c.g,c.b)),.2); return c*(.42+.50*c); }
"""

    /**
     * El cuerpo en reposo (sus curvas, medidas en la imagen de Anderson), cómo se deforma, cuánto sube la piel junto a los
     * bracitos y lo que se ha movido el agua de dentro.
     */
    const val FORMA = """
uniform sampler2D uAgua;
float bulto(vec3 d,vec2 c,float a,float k){ return a*exp(k*(dot(d.xy,c)-1.)); }
float radio(vec3 d){
  // (cada bulto es una cresta que sigue un poco hacia atrás: así el perfil es el mismo aunque gire algo)
  vec3 e=normalize(vec3(d.xy,d.z*.72)),g=normalize(vec3(d.xy,d.z*.42)); float s=smoothstep(.0,.55,length(d.xy));
  return .920+bulto(e,vec2(-.075,.997),.172,4.9)+s*bulto(g,vec2(-.394,.919),-.205,24.4)
    +bulto(e,vec2(-.878,.478),.130,18.7)+bulto(e,vec2(-.988,-.156),.205,20.2)
    +bulto(e,vec2(.829,-.559),.035,38.8)+bulto(e,vec2(.931,-.364),.109,8.2)+bulto(e,vec2(-.148,-.989),.104,5.5);
}
vec3 deforma(vec3 p){
  float h=max(p.y+.2,0.),b=max(-p.y,0.);
  p.xz+=LAG.xz*h*h; p.x+=LAG.y*b*b;
  p.y*=SQ; p.xz*=inversesqrt(max(SQ,.2));
  float y2=p.y*p.y-.3; p.x+=CURX*y2; p.z+=CURZ*y2;
  float a=TORCER*p.y,c=cos(a),s=sin(a); p.xz=vec2(c*p.x+s*p.z,c*p.z-s*p.x);
  return p;
}
vec3 mundo(vec3 p){ return vec3(dot(P[4].xyz,p),dot(P[5].xyz,p),dot(P[6].xyz,p))*TAM+POS; }
vec3 gira(vec3 n){ return vec3(dot(P[4].xyz,n),dot(P[5].xyz,n),dot(P[6].xyz,n)); }
// dos gotas que se juntan: cuánto sale una hacia la otra si las separa d y se miran con un coseno c (las dos llegan justo a la
// misma curva, así que se unen sin escalón con cualquier ángulo; de ahí para dentro, la otra tapa)
float puente(float d,float c,float k){ if(d>=k) return 0.; float m=max(1.-c,.04); if(d<=m*k*.25) return k*.25; float s=(sqrt(k)-sqrt(max(k-m*(k-d),0.)))/m; return s*s; }
#define ACORTA 1.45
// junto al hombro la piel sube hacia el brazo: así nace de ella, sin corte
float alza(vec3 p){
  float s=0.; vec3 d=normalize(p);
  for(int i=0;i<2;i++){
    int j=48+i*6; float w=smoothstep(.35,.75,dot(d,normalize(P[j+1].xyz))); if(w<=0.) continue;
    for(int m=0;m<3;m++){ vec4 a=P[j+m],b=P[j+m+1]; vec3 q=p-a.xyz,l=b.xyz-a.xyz; float t=clamp(dot(q,l)/max(dot(l,l),1e-5),0.,1.),k=P[60+i].x*max(1.-ACORTA*(float(m)+t)*.2,0.);
      if(k>0.){ vec3 z=q-l*t; float h=max(length(z),1e-4); s=max(s,w*puente(max(h-mix(a.w,b.w,t),0.),dot(z,d)/h,k)); } }
  }
  return s;
}
// lo que se curva la piel hacia el fondo (tres puntos seguidos en la dirección en que se mira): con eso se sabe a cuánto del borde está cada sitio
float curva(vec3 a,vec3 p,vec3 b,vec3 n){ vec3 l=a-b; return clamp(-4.*dot(a+b-2.*p,n)/dot(l,l),.45,2.8); }
// lo que se ha movido el agua en ese sitio del disco (una curva suave por sus 32 x 32 puntos)
vec2 remolino(vec2 u){
  vec2 q=(u/2.24+.5)*32.-.5,i=floor(q),f=q-i,f2=f*f,f3=f2*f,w0=(1.-f)*(1.-f)*(1.-f)/6.,w1=(4.-6.*f2+3.*f3)/6.,w3=f3/6.,g0=w0+w1,g1=1.-g0;
  vec2 a=(i-.5+w1/g0)/32.,b=(i+1.5+w3/g1)/32.;
  return g0.y*(g0.x*textureLod(uAgua,a,0.).xy+g1.x*textureLod(uAgua,vec2(b.x,a.y),0.).xy)+g1.y*(g0.x*textureLod(uAgua,vec2(a.x,b.y),0.).xy+g1.x*textureLod(uAgua,b,0.).xy);
}
// dónde cae en el disco: en la pantalla (las luces no giran con ella) y en su cuerpo (los pliegues, sí; P[32].y es su ladeo)
vec4 disco(vec3 d){ vec2 g=vec2(dot(P[4].xyz,d),dot(P[5].xyz,d)); float la=P[32].y,cl=cos(la),sl=sin(la); return vec4(g,cl*g.x+sl*g.y,cl*g.y-sl*g.x); }
"""

    /** Las luces del estudio: lo que se refleja en la gelatina (una ventana arriba a la derecha, violeta a la izquierda, el suelo). */
    const val LUCES = """
#define ACENTO P[34].rgb
#define ACE P[34].w
vec3 estudio(vec3 r){
  vec3 c=vec3(.95,1.,1.)*1.5*exp(9.*(dot(r,vec3(.60,.76,-.25))-1.));
  c+=vec3(.25,.80,1.)*.9*exp(5.*(dot(r,vec3(-.42,.88,-.2))-1.));
  c+=vec3(.62,.30,1.)*1.1*exp(5.5*(dot(r,vec3(-.95,-.10,-.28))-1.));
  c+=vec3(.75,.95,1.)*1.35*exp(9.*(dot(r,vec3(-.38,-.90,-.2))-1.));
  c+=vec3(.20,.55,1.)*.9*exp(3.*(dot(r,vec3(.55,-.80,-.2))-1.));
  return c;
}
"""

    // ------------------------------------------------------------------------------------------------ el cuerpo
    /** El color de su agua en cada sitio, y su filo: lo mismo para el cuerpo y para los bracitos. */
    const val PIEL = """
uniform sampler2D uSeda,uA,uB;
// el fondo mira a la vez dónde está y hacia dónde mira la piel: así los bultos y las olas se notan
vec3 fondo(vec2 u,vec3 n){ vec2 w=mix(u,n.xy,.30); w=vec2(.9613*w.x+.2756*w.y,.9613*w.y-.2756*w.x); return texture(uA,w*.4717+.5).rgb; }
// la luz de los pliegues: van con el agua de dentro (m es lo que los arrastra); los hondos, más. Y ondean despacio, aunque esté quieta
vec3 pliegues(vec2 u,vec2 m){
  float q=max(1.-dot(u,u),0.); vec2 on=vec2(sin(u.y*3.1+T*.55)+.5*sin(u.y*6.3-T*.83+u.x*2.),sin(u.x*2.7-T*.47)+.5*sin(u.x*5.9+T*.71-u.y*2.2))*(.005+.018*q);
  vec4 s=texture(uSeda,(u+m)*.33+vec2(T*.011,-T*.007));
  vec3 p1=texture(uB,(u+m+on)*.4717+.5,-.6).rgb; float p2=texture(uB,(u*(1.+.03*sin(T*.4))+m*1.7-on*1.5)*.4717+.5,-.6).a;
  return (p1*(.60+.40*s.r+.45*PULSO)+vec3(.04,.60,.96)*p2*(.80+.5*s.a))*P[33].z;
}
// a qué distancia del borde se ve ese punto (en radios): x es lo de lado que está la piel y h, lo que se curva
float borde(float x,float h){ return TAM*(1.-x)/max(h,.45); }
// el filo: una línea de luz casi blanca, del mismo grueso por todas partes, suave por los dos lados y nunca más fina que un punto de la pantalla
float ancho(){ return max(.0105,1.25*PIX); }
vec4 filo(vec3 n,float t){
  vec2 m=normalize(n.xy+1e-4); float hot=max(smoothstep(.20,1.,dot(m,vec2(.55,.835))),smoothstep(.30,1.,dot(m,vec2(-.34,-.94)))),rosa=smoothstep(.75,1.,dot(m,vec2(-.94,-.34)));
  float g=ancho(),z=max(t-.75*g,0.)/g; return vec4(mix(mix(vec3(.60,1.02,1.05),vec3(.95,.88,1.05),rosa),vec3(1.02,1.05,1.05),hot),exp(-z*z*1.5));
}
// los brillos de algo mojado: pequeños, y van con las olas
float mojado(vec3 n){ return exp((dot(n,vec3(.503,.684,.528))-1.)*150.)+.7*exp((dot(n,vec3(-.349,-.797,.493))-1.)*110.); }
"""

    /** El cuerpo. La misma malla se dibuja dos veces: el agua y, encima, la cara (uCapa.x = -1: un pelo más cerca). */
    const val CUERPO_VS = """
layout(location=0) in vec3 aD;
layout(location=1) in vec4 aR;    // hasta dónde llega en reposo, y hacia dónde crece
layout(location=2) in vec4 aW;    // la ola que pasa por ahí: su altura y su pendiente
layout(location=3) in float aL;   // y su curva (una cresta junta la luz)
uniform vec4 uCapa;
centroid out vec3 vN; out vec3 vP,vD; out vec4 vU; centroid out vec4 vM; centroid out float vH; float AZ;   // (centroid: en el borde de un triángulo, sin pasarse de él)
vec3 piel(vec3 q,float r){ q=normalize(q); vec3 p=q*r; AZ=alza(p); return deforma(p+q*AZ); }
void main(){
  // (t1 va hacia quien mira: así se mide de paso lo que se curva la piel hacia el fondo)
  vec3 d=aD,t1=P[6].xyz-d*dot(P[6].xyz,d); t1=dot(t1,t1)>1e-3?normalize(t1):normalize(cross(d,abs(d.y)<.9?vec3(0.,1.,0.):vec3(1.,0.,0.)));
  vec3 t2=cross(d,t1),g=aR.yzw+aW.yzw; float r=aR.x+aW.x; const float e=.03;
  float g1=dot(g,t1)*e,g2=dot(g,t2)*e,c1=.5*(radio(normalize(d+e*t1))+radio(normalize(d-e*t1)))-aR.x+.25*e*e*aL;
  vec3 p=piel(d,r); float az=AZ; vec3 a=piel(d+e*t1,r+g1+c1),b=piel(d-e*t1,r-g1+c1),n=normalize(cross(a-b,piel(d+e*t2,r+g2)-piel(d-e*t2,r-g2)));
  vN=gira(n); vH=curva(a,p,b,n); vP=mundo(p); vD=d; vU=disco(d); vM=vec4(remolino(vU.zw),max(-aL,0.),az*20.);
  gl_Position=camara(vP); if(uCapa.x<-.5) gl_Position.z-=.0006*gl_Position.w;
}
"""

    /**
     * Las dos capas finas de agua de dentro: dos membranas cerradas, transparentes, que solo se ven donde se ponen de
     * canto. Van con las olas, pero tarde y más, y las arrastra el agua de dentro.
     */
    const val CAPA_VS = """
layout(location=0) in vec3 aD;
layout(location=1) in vec4 aR;
layout(location=2) in vec4 aW;
layout(location=3) in vec4 aC;    // su color, y lo que se curva hacia delante
layout(location=4) in float aH;
uniform vec4 uCapa;
centroid out vec3 vN,vC; out vec3 vP; centroid out float vH;
vec3 capa(vec3 q,float r){ return deforma(normalize(q)*r); }
void main(){
  vec3 d=aD,t1=P[6].xyz-d*dot(P[6].xyz,d); t1=dot(t1,t1)>1e-3?normalize(t1):normalize(cross(d,abs(d.y)<.9?vec3(0.,1.,0.):vec3(1.,0.,0.))); vec3 t2=cross(d,t1); float k=uCapa.x<.5?CAPAS.y:CAPAS.z,j=uCapa.x*2.4+1.;
  // (y nunca están quietas del todo)
  float w=CAPAS.w*(sin(3.1*d.x+2.2*d.y+T*1.1*j)*sin(2.7*d.z-1.9*d.y+T*.8+j)+.6*sin(5.3*d.y-3.1*d.x-T*1.4+j));
  float r=min(aR.x+aW.x*k+w,(aR.x/max(aR.x,.01))*(radio(d)+aH)*.988); vec3 g=aR.yzw+aW.yzw*k;
  const float e=.03; float g1=dot(g,t1)*e,g2=dot(g,t2)*e;
  vec2 m=-remolino(disco(d).zw)*(uCapa.x<.5?.35:.55); float la=P[32].y; vec3 z=vec3(m,0.);
  vec3 p=capa(d,r),a=capa(d+e*t1,r+g1+aC.w),b=capa(d-e*t1,r-g1+aC.w),n=normalize(cross(a-b,capa(d+e*t2,r+g2)-capa(d-e*t2,r-g2)));
  vN=gira(n); vH=curva(a,p,b,n); vP=mundo(p+z); vC=aC.rgb; gl_Position=camara(vP);
}
"""
    const val CAPA_FS = """
uniform vec4 uCapa;
centroid in vec3 vN,vC; in vec3 vP; centroid in float vH;
out vec4 o;
void main(){
  vec3 v=normalize(vec3(0.,0.,CAM)-vP); float nv=clamp(dot(normalize(vN),v),0.,1.),t=TAM*(1.-sqrt(max(1.-nv*nv,0.)))/max(vH,.45);
  // el canto: una cinta de luz suave por fuera y por dentro, y un velo que se deshace hacia el centro
  float g=max(.0113,1.1*PIX),z=(t-1.6*g)/g,l=z<0.?exp(-z*z):mix(exp(-z*z),exp(-(t-1.6*g)/.046),.55); l*=smoothstep(0.,.5*g,t);
  vec3 c=min(vC*l*CAPAS.x*(1.+.45*PULSO),vec3(1.)); o=vec4(tono(c),0.);
}
"""

    /** La cara: ojos, cejas, boca, colorete y gafas, pintados sobre la piel (así giran y se estiran con ella). */
    const val CARA = """
#define CARA P[24]
#define OI P[25]
#define OD P[26]
#define OJOS P[27]
#define CEI P[28]
#define CED P[29]
#define BOCA P[30]
#define BOC2 P[31]
#define EXTRA P[32]
#define LID P[35]
float smax(float a,float b,float k){ float h=max(k-abs(a-b),0.)/k; return max(a,b)+h*h*k*.25; }
float smin(float a,float b,float k){ return -smax(-a,-b,k); }
float seg(vec2 p,vec2 a,vec2 b,float r){ vec2 q=p-a,l=b-a; return length(q-l*clamp(dot(q,l)/dot(l,l),0.,1.))-r; }
vec4 suyo;   // lo que no cambia de color con la portada: corazones, estrellas y colorete
void pinta(inout vec4 c,vec3 col,float a){ c=vec4(c.rgb*(1.-a)+col*a,c.a+a*(1.-c.a)); }
float tinta(float d,float fw){ return clamp(.5-d/fw,0.,1.); }
float corazon(vec2 p){ p.x=abs(p.x); p.y+=.6; if(p.y+p.x>1.) return sqrt(dot(p-vec2(.25,.75),p-vec2(.25,.75)))-.35355;
  vec2 a=p-vec2(0.,1.),b=p-.5*max(p.x+p.y,0.); return sqrt(min(dot(a,a),dot(b,b)))*sign(p.x-p.y); }
float estrella(vec2 p,float r){ const vec2 k1=vec2(.80901699,-.58778525),k2=vec2(-k1.x,k1.y); p.x=abs(p.x); p-=2.*max(dot(k1,p),0.)*k1; p-=2.*max(dot(k2,p),0.)*k2;
  p.x=abs(p.x); p.y-=r; vec2 ba=.42*vec2(-k1.y,k1.x)-vec2(0.,1.); float h=clamp(dot(p,ba)/dot(ba,ba),0.,r); return length(p-ba*h)*sign(p.y*ba.x-p.x*ba.y); }
// un ojo: p desde su centro, E = (abierto, risa, mira x, mira y), l = -1 el izquierdo, 1 el derecho
void ojo(inout vec4 c,vec2 p,vec4 E,float l,vec3 nl,float fw){
  float ab=E.x,ri=E.y,tipo=OJOS.y,gl=OJOS.z,ge=1.-smoothstep(.10,.50,gl);
  float hu=mix(-.034,.208,ab),hl=mix(.074,.196,ab),yc=-.020*(1.-ab),w=mix(.170,.186,ab);
  float t=clamp(p.x/w,-1.,1.),q=sqrt(max(1.-t*t,1e-4)),g=t/(w*q);
  float su=(p.y-yc-hu*q)/sqrt(1.+min(hu*hu*g*g,12.)),sl=(yc-hl*q-p.y)/sqrt(1.+min(hl*hl*g*g,12.));
  float d=smax(smax(su,sl,.030),abs(p.x)-w,.02);
  // contenta: un arco alto y fino, de puntas redondas
  if(ri>.01){ vec2 z=vec2(abs(p.x),p.y+.104); float an=min(atan(z.x,z.y),1.40),ds=length(z-.181*vec2(sin(an),cos(an)))-.0185-.041*cos(an*1.122); d=mix(d,ds,ri); hu=mix(hu,.237,ri); hl=mix(hl,-.082,ri); yc=mix(yc,-.094,ri); w=mix(w,.198,ri); }
  // los párpados: el de arriba (con su inclinación: enfado o pena) y la mejilla que sube
  float par=LID.x*(1.-ri),inc=LID.y;
  float pa=p.y-(.235-.30*par)-inc*l*p.x-.35*par*(-p.x*p.x); if(par>.01||abs(inc)>.01) d=smax(d,pa*mix(1.,.95,abs(inc)),.022);
  float me=LID.z*(1.-ri); if(me>.01) d=smax(d,(-.235+.27*me-1.6*me*p.x*p.x)-p.y,.022);
  float a=tinta(d,fw);
  float vivo=ab*(1.-ri);
  // resplandor alrededor
  float hb=max(hl,0.),hm=.5*(max(hu,0.)+hb)+.01; float re=max(length((p-vec2(0.,yc+.5*(max(hu,0.)-hb)))/vec2(w,hm))-1.,0.)*min(w,hm); re=mix(re,max(d,0.),min(ri*1.5,1.));
  c.rgb+=vec3(.10,.42,.95)*(.34*exp(-re*24.))*(1.-a)*ge;
  vec3 col=mix(vec3(.62,.985,1.),vec3(.50,.93,.99),smoothstep(-.04,.17,p.y-yc));
  if(vivo>.02){
    // el globo del ojo: blanco con sombra del párpado; el iris, más hondo (se mueve menos que la piel)
    vec2 m=E.zw*vec2(.060,.054)-nl.xy*.030+vec2(-.012*l,.004); vec2 z=p-m; float r=length(z),ir=.170+.003*sin(T*1.7),pu=.088*OJOS.x;
    vec3 bl=mix(vec3(.90,.995,1.),vec3(.62,.86,1.),smoothstep(.02,.20,p.y)*.7)*1.10;
    float an=atan(z.y,z.x),fi=.5+.5*sin(an*17.+3.*sin(an*5.)+1.)*.6+.25*sin(an*41.+T*.2);
    float y=z.y/ir;
    vec3 iris=mix(vec3(.10,.90,1.),vec3(.030,.14,.50),smoothstep(-.95,.45,y));
    iris=mix(iris,vec3(.015,.05,.26),smoothstep(.35,1.,y)*.8);
    iris+=vec3(.12,.55,.62)*fi*smoothstep(.45,1.,r/ir)*smoothstep(.25,-.8,y)*.75;
    iris+=vec3(.20,.95,1.)*exp(-24.*(1.-r/ir)*(1.-r/ir))*smoothstep(.2,-1.,y)*.55;
    iris*=mix(1.,.45,smoothstep(.86,1.,r/ir));
    float pp=smoothstep(pu+.013,pu-.010,r);
    iris=mix(iris,vec3(.008,.030,.150)+vec3(.02,.08,.26)*smoothstep(.02,-.07,z.y),pp);
    bl=mix(bl,iris,smoothstep(ir+fw*.6,ir-fw*.6,r));
    // sombra del párpado de arriba
    bl*=mix(.45,1.,smoothstep(.0,.055,-max(su,par+abs(inc)>.01?pa:-1.)));
    // los brillos (el grande late un poco)
    float gB=1.+.25*OJOS.w; vec2 h1=z-vec2(.062,.070),h2=z-vec2(-.060,-.074);
    bl=mix(bl,vec3(1.25),smoothstep(fw,-fw,length(h1*vec2(1.,.92))-.043*gB));
    bl=mix(bl,vec3(1.1),smoothstep(fw,-fw,length(h2)-.020*gB)*.95);
    bl=mix(bl,vec3(.9,1.,1.),smoothstep(fw,-fw,length(z-vec2(.012,.092))-.0085)*.8);
    bl=mix(bl,vec3(.7,.95,1.),smoothstep(fw,-fw,length(z-vec2(-.028,.034))-.0065)*.7);
    col=mix(col,bl,smoothstep(.02,.30,vivo));
    // pestañas en la esquina de fuera
    vec2 e=vec2(p.x*l,p.y); float pe=min(min(seg(e,vec2(.150,.110),vec2(.205,.150),.0075),seg(e,vec2(.170,.070),vec2(.226,.096),.0075)),seg(e,vec2(.118,.146),vec2(.160,.196),.0065));
    pinta(c,vec3(.010,.035,.17),tinta(pe,fw)*vivo*.85*(1.-par)*ge);
  }
  pinta(c,col,a*ge);
  if(gl>.01){
    // el dibujo crece desde el centro del ojo (y se encoge al irse), no se funde: rosa sobre azul saldría marrón
    float gs=max(gl,.05),dg=1.; vec3 k=vec3(1.); p/=gs; fw/=gs;
    if(tipo<1.5){ dg=corazon(vec2(p.x,p.y+.02)/.30)*.30; k=mix(vec3(1.,.28,.62),vec3(1.,.55,.82),smoothstep(-.1,.16,p.y)); }
    else if(tipo<2.5){ dg=estrella(p,.21)-.012; k=mix(vec3(1.,.80,.30),vec3(1.,.98,.75),smoothstep(-.14,.16,p.y)); }
    else if(tipo<3.5){ vec2 z=vec2(p.x*l,p.y); dg=min(seg(z,vec2(-.115,0.),vec2(.10,.105),.024),seg(z,vec2(-.115,0.),vec2(.10,-.105),.024)); k=vec3(.68,.98,1.); }
    else if(tipo<4.5){ float r=length(p),an=atan(p.y,p.x*l)+T*5.; float es=abs(fract((an/6.2832)+r*13.)-.5)/13.-.012; dg=max(es,r-.17); k=vec3(.68,.95,1.); }
    else { dg=min(seg(p,vec2(-.10,.10),vec2(.10,-.10),.026),seg(p,vec2(.10,.10),vec2(-.10,-.10),.026)); k=vec3(.68,.95,1.); }
    vec3 lu=k*.30*exp(-max(dg,0.)*22.)*min(gl*2.,1.)*(1.-tinta(dg,fw)),re=k*1.12+.25*smoothstep(fw,-fw,length(p-vec2(.055,.075))-.028)*step(tipo,2.5); float ag=tinta(dg,fw)*smoothstep(.04,.22,gl);
    if(tipo<2.5){ suyo.rgb+=lu; pinta(suyo,re,ag); } else { c.rgb+=lu; pinta(c,re,ag); }
  }
}
void ceja(inout vec4 c,vec2 p,vec4 K,float l,float fw){
  if(K.z<.01) return; p.y-=.285+K.x; p.x*=l; float s=-sin(K.y),k=cos(K.y); p=vec2(k*p.x+s*p.y,k*p.y-s*p.x);
  p.y+=K.w*p.x*p.x; float t=clamp((p.x+.105)/.21,0.,1.); float r=mix(.034,.019,t)*(1.-.35*pow(abs(2.*t-1.),6.));
  float d=length(vec2(p.x-mix(-.105,.105,t),p.y))-r;
  c.rgb+=vec3(.10,.45,.95)*.22*exp(-max(d,0.)*26.)*K.z; pinta(c,mix(vec3(.42,.86,1.),vec3(.72,.98,1.),smoothstep(-.02,.03,p.y))*1.05,tinta(d,fw)*K.z);
}
void boca(inout vec4 c,vec2 p,float fw){
  float w=BOCA.x,h=BOCA.y,s=BOCA.z,o=BOCA.w; p.x-=BOC2.x; float cat=BOC2.y;
  if(cat<.99){
    float t=clamp(p.x/w,-1.,1.),q=sqrt(max(1.-t*t,1e-4)),cu=s*.42*w,g=.011;
    float up=cu*t*t+g*q*.6,lo=cu-(h+cu+g)*q; if(s<0.) lo=cu*t*t-(h+g)*q;
    float gu=2.*cu*t/w,gd=(h+cu+g)*t/(w*q);
    up=mix(up,(.5*h+g)*q,o); lo=mix(lo,-(.5*h+g)*q,o);
    float du=(p.y-up)/sqrt(1.+min(gu*gu+o*h*h*.25*t*t/(w*w*q*q),12.)),dl=(lo-p.y)/sqrt(1.+min(gd*gd,12.));
    float d=smax(smax(du,dl,.020),abs(p.x)-w,.012);
    float a=tinta(d,fw)*(1.-cat);
    float hm=.5*h+.03; float re=max(length((p-vec2(0.,mix(-.5*h,0.,o)))/vec2(w,hm))-1.,0.)*min(w,hm); c.rgb+=vec3(.10,.40,.95)*.30*exp(-re*26.)*(1.-a)*(1.-cat);
    // cerrada es una línea de luz; abierta, el paladar lila y la lengua clara
    float ab=smoothstep(.012,.06,h);
    vec3 in_=mix(vec3(.58,.50,.92),vec3(.68,.57,.94),smoothstep(-h,0.,p.y));
    float le=length((p-vec2(0.,mix(-h*1.02,-h*.60,o)))/vec2(w*.92,h*.52))-1.;
    in_=mix(in_,mix(vec3(.42,.85,.97),vec3(.66,.97,.99),smoothstep(-h,-h*.45,p.y)),smoothstep(.04,-.04,le)*BOC2.w);
    float di=smoothstep(-.030-fw,-.030+fw,(p.y-up)); in_=mix(in_,vec3(.96,1.,1.),di*BOC2.z);
    pinta(c,mix(vec3(.66,.98,1.)*1.1,in_,ab),a);
  }
  if(cat>.01){ vec2 z=vec2(abs(p.x)-.052,p.y+.012); float d=abs(length(z)-.052)-.0125; d=max(d,z.y-.004); d=min(d,length(vec2(abs(p.x)-.104,p.y+.010))-.0125);
    c.rgb+=vec3(.10,.40,.95)*.25*exp(-max(d,0.)*26.)*cat; pinta(c,vec3(.68,.98,1.)*1.1,tinta(d,fw)*cat); }
}
void gafas(inout vec4 c,vec2 p,float g,float fw){
  if(g<.01) return; p.y-=.090+(1.-g)*.62; vec2 z=vec2(abs(p.x)-.352,p.y);
  vec2 b=vec2(.250,.192); z.x-=.10*z.y; vec2 qz=abs(z)-b+.085; float d=length(max(qz,0.))+min(max(qz.x,qz.y),0.)-.085;
  d=smax(d,z.y-.158-.06*z.x,.03); float pu=max(abs(p.y-.105+.35*p.x*p.x)-.022,abs(p.x)-.16); d=min(d,pu);
  float a=tinta(d,fw)*smoothstep(0.,.25,g); float br=smoothstep(.010,.0,abs(d+.012)-.004);
  float lu=smoothstep(.05,.0,abs(z.x*.8+z.y*1.1-.10+.25*sin(T*.7))-.035)+.6*smoothstep(.03,0.,abs(z.x*.8+z.y*1.1+.02+.25*sin(T*.7))-.012);
  vec3 col=mix(vec3(.02,.025,.09),vec3(.10,.08,.34),smoothstep(.12,-.14,z.y))+vec3(.45,.75,1.)*lu*.40+mix(vec3(.55,.30,1.),vec3(.25,.95,1.),smoothstep(-.4,.4,p.x))*br*1.3;
  c.rgb+=vec3(.25,.30,1.)*.25*exp(-max(d,0.)*20.)*(1.-a)*g; pinta(c,col,a);
}
vec4 cara(vec3 d,vec3 nl,vec4 c,float fwd){
  // la cara resbala por la piel (CARA.xy) y se ladea (CARA.z)
  float a=-CARA.x,s=sin(a),k=cos(a); d=vec3(k*d.x+s*d.z,d.y,k*d.z-s*d.x); a=CARA.y; s=sin(a);k=cos(a); d=vec3(d.x,k*d.y-s*d.z,s*d.y+k*d.z);
  if(d.z<.12) return c;
  float th=acos(clamp(d.z,-1.,1.)); vec2 q=d.xy*(th/max(sin(th),1e-3))/CARA.w; s=sin(CARA.z);k=cos(CARA.z); q=vec2(k*q.x+s*q.y,k*q.y-s*q.x);
  float fw=fwd/CARA.w*1.15;
  if(dot(q,q)>1.4) return c;
  if(EXTRA.x>.01){ vec2 z=vec2(abs(q.x)-.50,q.y+.115)/vec2(.150,.085); float b=exp(-dot(z,z)*1.3); float ra=smoothstep(.45,.0,abs(fract((q.x*sign(q.x)+q.y*.5)*17.)-.5)-.12)*step(dot(z,z),.75); pinta(suyo,vec3(1.,.36,.80),(b*.55+ra*.16*b)*EXTRA.x); }
  ojo(c,q-vec2(-.370,.075),OI,-1.,nl,fw); ojo(c,q-vec2(.370,.075),OD,1.,nl,fw);
  ceja(c,q-vec2(-.370,.075),CEI,-1.,fw); ceja(c,q-vec2(.370,.075),CED,1.,fw);
  boca(c,q-vec2(0.,-.075-.095*EXTRA.z),fw); gafas(c,q,EXTRA.z,fw);
  return vec4(suTono(c.rgb)*(1.-suyo.a)+suyo.rgb,c.a+suyo.a*(1.-c.a));
}
"""

    /** El agua: su color de fondo y sus pliegues de seda ([MascotaSeda]), el filo, y la luz que juntan las olas. */
    const val CUERPO_FS = """
centroid in vec3 vN; in vec3 vP,vD; in vec4 vU; centroid in vec4 vM; centroid in float vH;
out vec4 o;
void main(){
  vec3 v=normalize(vec3(0.,0.,CAM)-vP),n=normalize(vN);
  float nv=clamp(dot(n,v),0.,1.),x=sqrt(max(1.-nv*nv,0.)),e=1.-nv,t=borde(x,vH);   // x: de 0 (centro) a 1 (borde)
  vec2 u=vU.zw; vec3 k=fondo(vU.xy,n)+pliegues(u,vM.xy);
  // vetas muy finas y motas, dentro
  k+=vec3(.02,.15,.45)*pow(texture(uSeda,u*.62+vM.xy*1.2+vec2(-T*.004,T*.009)).a,6.)*smoothstep(.25,.75,x)*.10;
  // el corazón de luz: late con el bombo
  float co=exp(-3.2*dot(vD.xy-vec2(.02,-.30),vD.xy-vec2(.02,-.30)));
  k+=mix(vec3(.05,.20,.85),ACENTO*.7,ACE*.6)*co*(.55*PULSO+.05*ENERGIA)*smoothstep(1.,.2,x);
  k=mix(k,k*(.55+ACENTO*.9),ACE*.35*smoothstep(.5,1.,x));
  // la cresta de una ola junta la luz, como en el fondo de una piscina
  float cr=vM.z*.22; k+=vec3(.05,.42,1.)*min(cr+cr*cr*1.6,1.2)*(.35+.65*x)*.55;
  vec4 f=filo(n,t); float su=smoothstep(.04,.5,vM.w); f.a*=1.-smoothstep(.02,.30,vM.w); k=mix(k,f.rgb,f.a*P[33].y); k+=estudio(reflect(-v,n))*pow(e,3.6)*.16*P[33].x; k+=vec3(.80,.97,1.)*mojado(n)*.42*P[33].x;
  float al=mix(.94,.985,smoothstep(.2,.9,x)),bor=max(smoothstep(0.,ancho(),t),su)*(1.-smoothstep(.24,.78,vM.w)*smoothstep(.80,.99,x)); k=min(k,vec3(1.05))*mix(1.,.80,DORMIDA);   // (donde sube al hombro no hay canto: se funde con el bracito, que ya está debajo)
  o=vec4(tono(k)*bor,al*bor);
}
"""

    /** Para dibujar esas dos texturas (una vez): color por punto y, en los pliegues, cómo se apaga a cada lado, con sus fibras. */
    const val HORNO_VS = """
layout(location=0) in vec4 aP; layout(location=1) in vec4 aC;
out vec2 vW; out vec4 vC;
void main(){ vW=aP.zw; vC=aC; gl_Position=vec4(aP.xy*.94340,0.,1.); }
"""
    const val HORNO_FS = """
in vec2 vW; in vec4 vC; out vec4 o;
float h1(vec2 p){ return fract(sin(dot(p,vec2(41.3,289.1)))*43758.5); }
float ru(vec2 p){ vec2 i=floor(p),f=fract(p); f=f*f*(3.-2.*f); return mix(mix(h1(i),h1(i+vec2(1.,0.)),f.x),mix(h1(i+vec2(0.,1.)),h1(i+1.),f.x),f.y); }
void main(){
  if(vW.x<0.){ o=vC; return; }
  float s=abs(vW.y),k=max((exp(-s)-.0743)/.9257,0.),fi=.62*ru(vec2(vW.x*2.4,vW.y*3.4+vW.x))+.38*ru(vec2(vW.x*5.,vW.y*8.+7.));
  o=vC*k*mix(1.,.55+.95*fi,smoothstep(.05,.8,s));
}
"""

    /** La pasada de la cara: la misma piel, solo con lo pintado (y un poco del reflejo del estudio por encima). */
    const val ROSTRO_FS = """
centroid in vec3 vN; in vec3 vP,vD;
out vec4 o;
void main(){
  vec3 v=normalize(vec3(0.,0.,CAM)-vP),n=normalize(vN);
  vec3 nl=vec3(dot(vec3(P[4].x,P[5].x,P[6].x),n),dot(vec3(P[4].y,P[5].y,P[6].y),n),dot(vec3(P[4].z,P[5].z,P[6].z),n));
  vec3 vl=vec3(dot(vec3(P[4].x,P[5].x,P[6].x),v),dot(vec3(P[4].y,P[5].y,P[6].y),v),dot(vec3(P[4].z,P[5].z,P[6].z),v));
  float fwd=max(.5*(length(dFdx(vD.xy))+length(dFdy(vD.xy))),1e-4); suyo=vec4(0.); vec4 k=cara(vD,nl-vl*dot(nl,vl),vec4(0.),fwd);
  if(k.a<.002&&max(k.r,max(k.g,k.b))<.002) discard;
  float e=1.-clamp(dot(n,v),0.,1.); k.rgb+=tono(estudio(reflect(-v,n)))*(.02+.6*pow(e,3.5))*k.a*.5;
  o=k*smoothstep(.0,.16,1.-e);
}
"""

    // ------------------------------------------------------------------------------------------------ los bracitos
    /** Cada uno: un tubo de agua por sus seis puntos ([Brazo]), con la mano redonda. Donde nace se ensancha hasta unirse a la piel. */
    const val BRAZO_VS = """
layout(location=0) in vec2 aU;   // a lo largo (0 a 1 el brazo, 1 a 2 la mano redonda) y alrededor
centroid out vec3 vN,vC; out vec3 vP; out vec4 vU; centroid out vec4 vB,vS; centroid out float vH;
int J; vec3 Z,SU; float K,ALTO,RA;
vec4 nodo(int i){ return i<0?2.*P[J]-P[J+1]:i>5?2.*P[J+5]-P[J+4]:P[J+i]; }
vec4 tubo(float s,float f){
  float u=clamp(s,0.,1.),c=max(s-1.,0.)*1.5708,x=u*5.; int i=int(min(x,4.999)); float g=x-float(i); vec4 a=nodo(i-1),b=nodo(i),d=nodo(i+1),e=nodo(i+2);
  vec4 q=b+.5*g*(d-a+g*(2.*a-5.*b+4.*d-e+g*(3.*(b-d)+e-a))); vec3 t=normalize((d-a+g*(2.*(2.*a-5.*b+4.*d-e)+g*3.*(3.*(b-d)+e-a))).xyz+vec3(1e-5));
  if(s<0.){ q=vec4(P[J].xyz*(1.+s*1.6),P[J].w); t=normalize(P[J+1].xyz-P[J].xyz); }   // (la raíz sigue hacia el centro del cuerpo: su boca abierta no se ve nunca)
  vec3 l=cross(Z,t); l=normalize(l+cross(vec3(.31,.17,.9),t)*.02); vec3 k=cross(t,l),o=l*cos(f)+k*sin(f)*mix(1.,.90,smoothstep(.1,.5,u)),p=q.xyz+t*q.w*sin(c)+o*q.w*cos(c);
  float hr=1.5708*pow(clamp((s-.30)/1.70,0.,1.),1.7); SU=o*cos(hr)+t*sin(hr);   // (para los colores: como si se fuera redondeando desde el codo; si no, de punta parece un tubo cortado)
  RA=q.w; float m=length(p),al=min(m-radio(p/m)-ALTO,.6),ki=K*max(1.-ACORTA*u,0.); if(ki>.001) p+=o*puente(max(al,0.),dot(o,p)/m,ki);   // (al: lo alto que queda sobre la piel)
  return vec4(p,al);
}
void main(){
  int n=gl_InstanceID; J=48+n*6; Z=P[22+n].xyz; K=P[60+n].x; ALTO=P[60+n].y;
  float s0=aU.x<.08?mix(-.36,.08,aU.x/.08):aU.x,s=clamp(s0,.015,1.97),f=aU.y; const float e=.02; float es=e+.06*exp(-49.*(s-1.)*(s-1.));   // (donde empieza la mano, el doblez se reparte)
  vec4 q=tubo(s0,f); vH=1./RA; vC=gira(SU); vec3 p=deforma(q.xyz),pa=deforma(tubo(s+es,f).xyz)-deforma(tubo(s-es,f).xyz),pb=deforma(tubo(s,f+e*2.).xyz)-deforma(tubo(s,f-e*2.).xyz);
  vN=gira(normalize(cross(pb,pa))); vP=mundo(p); vU=disco(normalize(q.xyz)); vS=vec4(vU.zw,remolino(vU.zw)); vU.z=abs(gira(normalize(pa)).z); vB=vec4(s0,float(n),q.w,f);
  // vU.w: lo que se mete por delante del cuerpo (0 en su borde; crece hacia su centro), medido contra el borde de verdad en esa dirección
  vec3 bo=q.xyz-P[6].xyz*dot(q.xyz,P[6].xyz); bo/=max(length(bo),1e-4); vU.w=1.-length(gira(p).xy)/max(length(gira(deforma(bo*radio(bo))).xy),.2);
  gl_Position=camara(vP);
}
"""
    const val BRAZO_FS = """
uniform vec4 uCapa;     // x: 0 antes que el cuerpo (solo lo que falta donde nace, para que por fuera de ella no quede un hueco), 1 encima
centroid in vec3 vN,vC; in vec3 vP; in vec4 vU; centroid in vec4 vB,vS; centroid in float vH;
out vec4 o;
void main(){
  vec3 v=normalize(vec3(0.,0.,CAM)-vP),n=normalize(vN),nc=normalize(vC); float xc=clamp(dot(nc,v),0.,1.); xc=sqrt(1.-xc*xc);
  float nv=clamp(dot(n,v),0.,1.),e=1.-nv,x=sqrt(max(1.-nv*nv,0.)),t=borde(x,vH);
  // dn: por delante del cuerpo (0 en su borde y fuera, que ahí se ve entero); me: ahí, y cerca de donde nace, va saliendo del agua poco a poco, sin raya; fu: 0 donde nace (del color del cuerpo), 1 ya fuera
  // (y si toca la piel, se hunde en ella: cr es lo que tarda en salir, más cerca de donde nace)
  float dn=smoothstep(-.01,.10,vU.w),me=smoothstep(.02,.26,vU.w)*(1.-smoothstep(.25,.80,vB.x)),cr=mix(1.,.34,smoothstep(.45,.95,vB.x)),fu=smoothstep(.03*cr,.26*cr,vB.z)*(1.-.85*me);
  // por dentro, azul hondo y transparente; hacia los lados se va encendiendo, y la luz le entra por arriba
  vec4 s=texture(uSeda,vec2(vB.x*.42-T*.03+vB.y*.4,nc.x*.16+nc.y*.10+vB.x*.1)); float y=smoothstep(-.7,.9,nc.y),iz=vB.y<.5?1.:0.;
  vec3 c=mix(mix(vec3(.008,.035,.24),vec3(.020,.115,.62),smoothstep(.10,.74,xc)),mix(vec3(.06,.40,1.),vec3(.12,.66,1.),y),smoothstep(.56,1.,xc)); float cu=xc*max(dot(nc.xy,vec2(.42,-.90)),0.); c+=vec3(.04,.42,.95)*cu*cu*cu*.55; c+=vec3(.03,.22,.66)*pow(s.r,3.)*(.30+.70*xc)*.65*(1.-smoothstep(.40,.85,vB.x));   // (en la mano no: se apretarían en rayitas)
  c+=vec3(.16,.06,.40)*iz*smoothstep(.5,1.,xc)*(1.-smoothstep(.1,.8,vB.x)); float ca=1.-.9*smoothstep(.50,.85,vU.z)*(1.-smoothstep(.90,1.12,vB.x)); c+=vec3(.05,.40,.90)*exp(-t/.030)*.55*ca;
  // dos velos de agua a lo largo, como los pliegues del cuerpo (canto vivo por fuera; hacia dentro se deshacen), que ondulan despacio; y la luz que se junta en la mano
  float w=iz>.5?3.1416-vB.w:vB.w,d1=w-.78-.34*sin(vB.x*2.6-T*.55+vB.y*2.),d2=2.52+.22*sin(vB.x*3.1+T*.42+vB.y)-w,al1=smoothstep(.02,.40,vB.x)*(1.-smoothstep(.72,1.12,vB.x));
  float v1=smoothstep(-.34,.06,d1)*exp(-max(d1,0.)*2.4)*al1,v2=smoothstep(-.30,.05,d2)*exp(-max(d2,0.)*3.6)*al1; float vi=iz*(1.-smoothstep(.20,.95,vB.x));
  c+=mix(vec3(.05,.42,.95),vec3(.42,.20,.95),vi)*(v1*.95+v2*.62)+mix(vec3(.60,.95,1.),vec3(1.,.72,1.),vi)*(v1*v1*v1*.80+v2*v2*v2*.36);
  c+=vec3(.02,.30,.62)*smoothstep(.70,1.60,vB.x)*(.25+.75*smoothstep(.3,-.9,n.y))*.8;
  // (donde nace lleva la luz del cuerpo, con sus pliegues: así no se nota dónde acaba uno y empieza el otro)
  vec3 k=mix(fondo(vU.xy,n)+pliegues(vS.xy,vS.zw)+vec3(.05,.24,.28)*(1.-.6*CLARO),c,fu);
  // (si el brazo mira hacia aquí, detrás de la mano se verían varios cantos, uno dentro de otro: solo se marca el de la mano)
  vec4 f=filo(n,t); f.a*=ca*(1.-me*dn); k=mix(k,f.rgb*mix(vec3(1.),mix(vec3(.55,.90,1.),vec3(.85,1.,1.),y),fu),f.a*P[33].y);
  k+=estudio(reflect(-v,n))*(.01+.35*pow(e,3.4))*P[33].x*fu; k+=vec3(.80,.97,1.)*exp((dot(n,normalize(vec3(.36,.78,.51)))-1.)*60.)*.36*fu;
  // (nace dentro de ella: ahí se ve el cuerpo, y el brazo va apareciendo; su filo, desde el principio)
  float ha=mix(mix(mix(.80,.92,dn),.94,CLARO),.95,smoothstep(.30,.97,x)),al=max(ha*mix(1.,smoothstep(.07*cr,.24*cr,vB.z)*(1.-.92*me),dn),f.a*mix(1.,smoothstep(.03*cr,.12*cr,vB.z),dn)),bor=smoothstep(0.,ancho(),t);
  if(uCapa.x<.5) al=clamp((max(ha,f.a)-al)/max(1.-al,1e-3),0.,1.)*smoothstep(-.12,-.02,vB.z); k=min(k,vec3(1.05))*mix(1.,.80,DORMIDA)*(1.+.25*PULSO*fu);
  o=vec4(tono(k)*bor*al,al*bor);
}
"""

    // ------------------------------------------------------------------------------------------------ el aro
    const val ARO_VS = """
layout(location=0) in vec2 aA;   // vuelta y corte
#define ARO P[13]
#define ARO1 P[14]
#define ARO2 P[15]
out vec3 vP; centroid out vec4 vA; centroid out vec2 vW;
vec3 gira(vec3 p){ return vec3(dot(P[36].xyz,p),dot(P[37].xyz,p),dot(P[38].xyz,p)); }
vec3 via(float a){ float r=ARO.x*(1.+ARO1.w*.10*cos(2.*a-ARO1.z)); return gira(vec3(cos(a)*r,ARO1.x*sin(2.*a+ARO1.y)+ARO1.w*.6*sin(3.*a-ARO1.y*1.3),sin(a)*r)); }
void main(){
  // una cinta de agua: a los lados se ve ancha y, donde cruza por delante, de canto (un hilo de luz), como en su imagen; por eso se tuerce un poco a cada lado.
  // vW dice a qué altura de ella está cada punto (de -1, el canto de dentro, a 1, el de fuera) y lo ancha que se ve ahí. La primera es su resplandor: otra cinta, que mira siempre de frente
  float a=aA.x,g=gl_InstanceID<1?RES:0.,s2=sin(2.*a),tw=.66*s2*s2*smoothstep(0.,.35,sin(a)),ct=cos(tw),st=sin(tw);
  float an=ARO.y*(.62+.38*cos(a)*cos(a))*(1.+.08*sin(a*2.+T*.4)),al=max(ARO.z,1.2*PIX);
  vec3 c=via(a),t=via(a+.02)-via(a-.02),er=gira(vec3(cos(a),0.,sin(a))),y=vec3(P[36].y,P[37].y,P[38].y),e=er*ct-y*st,h=y*ct+er*st; vec2 l=normalize(vec2(t.y,-t.x)+1e-6); l*=sign(dot(l,c.xy)+1e-6);
  vec2 f=vec2(cos(aA.y),sin(aA.y)),m0=vec2(dot(e.xy,l)*an,dot(h.xy,l)*al); float w0=max(length(m0),1e-4); vec3 p=c+e*(f.x*an)+h*(f.y*al); vA=vec4(a,f.x,g,1.); vW=vec2(dot(m0,f)/w0,w0*TAM);
  if(g>0.){ // (por dentro de la curva, sin pasarse de su centro: se cruzaría consigo misma)
    vec2 q0=via(a-.05).xy,q2=via(a+.05).xy,d1=c.xy-q0,d2=q2-c.xy; float cu=2.*abs(d1.x*d2.y-d1.y*d2.x)/max(length(d1)*length(d2)*length(q2-q0),1e-6),wt=w0+g; if(f.x<0.) wt=min(wt,max(w0,.55/max(cu,.01)));
    p=c+vec3(l*f.x*wt,0.); vA.w=w0/wt; vW=vec2(f.x,wt*TAM); }
  vP=p*TAM+vec3(P[36].w,P[37].w,P[38].w);
  gl_Position=camara(vP);
}
"""
    const val ARO_FS = """
uniform sampler2D uSeda;
uniform vec4 uCapa;     // x: 0 el de atrás (se ve a través del cuerpo), 1 el de delante
#define ARO2 P[15]
in vec3 vP; centroid in vec4 vA; centroid in vec2 vW;
out vec4 o;
void main(){
  if((uCapa.x<.5)!=(vP.z<POS.z)) discard;
  // (el de atrás se va perdiendo al acercarse a ella: por dentro de su cuerpo no se ve ninguna raya)
  float fa=uCapa.x<.5?smoothstep(.96,1.42,length(vP.xy-POS.xy)/TAM):1.; if(fa<.004) discard;
  float lx=clamp((vP.x-POS.x)/(P[13].x*TAM)*.5+.5,0.,1.),z=(vP.z-POS.z)/(P[13].x*TAM),de=smoothstep(.25,.95,z),u=vW.x;
  // por dentro, azul (violeta a la izquierda); el canto de fuera se enciende: cian, o rosa donde es violeta
  vec3 ci=mix(vec3(.40,.11,.95),vec3(.09,.24,1.),smoothstep(.05,.36,lx)),ce=mix(vec3(.78,.40,1.),vec3(.12,.82,1.),smoothstep(.06,.34,lx));
  ci=mix(ci,vec3(.04,.33,1.),smoothstep(.55,1.,lx)); ci=mix(ci,ACENTO*.8,ACE*.5); ce=mix(ce,ACENTO,ACE*.5);
  float a1=cos(vA.x-ARO2.y),pu=exp(-(1.-a1)*30.)*1.1+exp(-(1.-cos(vA.x-ARO2.y-2.5))*70.)*.7,gp=(exp(-(1.-cos(vA.x-ARO2.z))*14.)+exp(-(1.-cos(vA.x+ARO2.z))*14.))*ARO2.w;
  float luz=(1.10+.40*PULSO*ARO2.x+.15*ENERGIA)*mix(.62,1.,smoothstep(-1.,.2,z));
  if(vA.z>0.){ // su resplandor
    float d=max(abs(u)-vA.w,0.)*vW.y/(RES*TAM),h=(.55*exp(-d*d*4.)+.45*exp(-d*d*28.))*smoothstep(1.,.55,abs(u)); if(CLARO>.5) discard;
    o=vec4(tono(mix(ci,ce,.30)*h*luz*(.20+.30*pu+.35*gp))*fa,0.); return; }
  // el canto de fuera, una línea casi blanca; el de dentro, más fina; en medio, agua clara que se enciende hacia fuera, con sus surcos y su polvo
  float e1=(1.-u)*vW.y,e2=(1.+u)*vW.y,g=max(.0068,1.10*PIX),h=max(.0048,.90*PIX),z1=(e1-1.15*g)/g,z2=(e2-h)/h;
  float lo=exp(-z1*z1),li=exp(-z2*z2)*(1.-lo),bor=smoothstep(0.,g,min(e1,e2)),s=vA.y,q=smoothstep(-.9,1.,u); q*=q;
  float su=texture(uSeda,vec2(s*.23+.4,vA.x*.02+T*.004)).r,po=texture(uSeda,vec2(vA.x*.9549+T*.05*ARO2.x,s*.17+.2)).b,me=.34+.30*su+smoothstep(.72,.98,po)*.8*(.4+AGUDOS)+pu*.45+gp*.8;
  if(CLARO>.5){ float al=clamp(.26+.70*lo+.45*li+gp+pu*.4,0.,.96)*(uCapa.x<.5?.75:1.)*bor; o=vec4(tono(tinte(mix(ci,ce,q))*(1.+.35*su))*al,al)*fa; return; }
  vec3 k=ci*me+ce*q*(.62+.24*su+.4*pu)+mix(ce,vec3(.86,1.,1.),.30+.30*de)*lo*(.75+pu+gp)+mix(ce,vec3(.80,1.,1.),.30)*li*(.50+.6*pu+.5*gp);
  k*=luz; float ma=max(k.r,max(k.g,k.b)); if(ma>1.) k=mix(k/ma,vec3(1.),.62*(1.-exp((1.-ma)*.9)));   // (si se pasa de luz, sigue siendo de su color: solo blanquea poco a poco)
  float al=clamp(.20+.18*q+.45*lo+.30*li,0.,.80)*(uCapa.x<.5?.8:1.); o=vec4(tono(k)*bor,al*bor)*fa;
}
"""

    // ------------------------------------------------------------------------------------------------ la estela
    /** El cometa que le da vueltas: varias hebras de luz que se abren hacia la cola. */
    const val ESTELA_VS = """
layout(location=0) in vec2 aK;   // de la cabeza (0) a la cola (1), y el lado
#define EST P[39]
#define ES2 P[40]
out vec4 vK;
vec3 gira(vec3 p){ return vec3(dot(P[41].xyz,p),dot(P[42].xyz,p),dot(P[43].xyz,p)); }
vec3 via(float k,float j){
  float a=EST.x-k*EST.y,h=fract(j*.61803+.13),ab=k*(1.-.35*k);
  float r=EST.w*(1.+ab*(.26*(h-.42)+.05*sin(a*2.3+j*2.1)))-.10*k*EST.w*h, y=ab*(.62*(fract(j*.37+.4)-.5)+.10*sin(a*1.7+j*1.3+T*.6));
  return gira(vec3(cos(a)*r,y,sin(a)*r))+POS*.6;
}
void main(){
  float j=float(gl_InstanceID),k=aK.x*(j<.5?1.:mix(1.,.62,fract(j*.71))); vec3 p=via(k,j),q=via(k+.012,j); vec4 a=camara(p),b=camara(q);
  vec2 t=normalize((b.xy/b.w-a.xy/a.w)/vec2(ESCX,ESCY)+1e-6),n=vec2(-t.y,t.x);
  float w=(j<.5?.050:.013+.010*fract(j*.47))*pow(max(1.-aK.x,0.),.75)*(.22+.78*smoothstep(0.,.07,aK.x))*ES2.x+1.1*PIX;
  p.xy+=n*aK.y*w*(p.z*.05+1.); vK=vec4(k,aK.y,j,aK.x); gl_Position=camara(p);
}
"""
    const val ESTELA_FS = """
#define EST P[39]
#define ES2 P[40]
in vec4 vK;
out vec4 o;
void main(){
  float k=vK.x,y=abs(vK.y),f=1.-y*y; f*=f; bool un=vK.z<.5;
  // la primera es una cinta de agua (sus dos cantos encendidos); las demás, hilos de luz que salen de ella y se abren
  float n=un?exp(-pow((y-.70)/.17,2.))*(1.-exp(-k*30.))+f*f*f*exp(-k*30.):f*f*f,br=un?(exp(-k*8.)*.95+pow(max(1.-vK.w,0.),1.7)*.50)*smoothstep(0.,.025,vK.w):(exp(-k*6.)*.75+pow(max(1.-vK.w,0.),1.6)*.42)*smoothstep(.03,.20,k);
  // la punta, blanca y un poco dorada; detrás, cian que se va a azul (a violeta en alguna hebra) y se deshace. Al apagarse no se queda gris: pierde primero el blanco
  float vi=smoothstep(.15,.85,EST.z),ac=ACE*.6+.38*smoothstep(.5,.95,ACE); vec3 c=mix(vec3(1.,.92,.70),mix(mix(vec3(.08,.36,1.),vec3(.10,.76,1.),vi),ACENTO,ac),max(smoothstep(.0,.06,k),1.-vi)); c=mix(c,fract(vK.z*.31)>.6?vec3(.46,.24,1.):vec3(.08,.34,1.),smoothstep(.14,.80,k));
  if(CLARO>.5){ float a=clamp((f*.55+n*.6)*br*EST.z*1.6,0.,.95)*.86; o=vec4(tono(mix(tinte(c),mix(mix(vec3(.06,.62,1.),ACENTO,ac),vec3(.30,.24,1.),smoothstep(.1,.7,k)),.62+.3*ac))*a,a); return; }
  c=c*f*(un?.55:.5)+mix(c,vec3(.86,1.,1.),(.30+.70*exp(-k*16.))*vi)*n*(un?.85:.70); o=vec4(tono(c)*br*EST.z,0.);
}
"""

    // ------------------------------------------------------------------------------------------------ las partículas
    /** Cada una: dónde está y su tamaño, qué es, su giro, su luz y lo cerca que está de morir, y su color. */
    const val PART_VS = """
layout(location=0) in vec2 aQ;
layout(location=1) in vec4 aP;    // x, y, z, tamaño
layout(location=2) in vec4 aT;    // qué es, giro, luz, desenfoque
layout(location=3) in vec4 aC;    // color y un número suyo
out vec2 vQ; out vec4 vT,vC; out float vZ;
void main(){
  float bo=1.7; vec4 c=camara(aP.xyz); float r=aP.w*bo+1.5*PIX;
  c.xy+=aQ*r*vec2(ESCX,ESCY); vQ=aQ*r/max(aP.w,1e-4); vT=aT; vC=aC; vZ=aP.w;
  gl_Position=c;
}
"""
    const val PART_FS = """
in vec2 vQ; in vec4 vT,vC; in float vZ;
out vec4 o;
float seg(vec2 p,vec2 a,vec2 b,float r){ vec2 q=p-a,l=b-a; return length(q-l*clamp(dot(q,l)/dot(l,l),0.,1.))-r; }
float corazon(vec2 p){ p.x=abs(p.x); p.y+=.6; if(p.y+p.x>1.) return sqrt(dot(p-vec2(.25,.75),p-vec2(.25,.75)))-.35355;
  vec2 a=p-vec2(0.,1.),b=p-.5*max(p.x+p.y,0.); return sqrt(min(dot(a,a),dot(b,b)))*sign(p.x-p.y); }
void main(){
  float s=sin(vT.y),k=cos(vT.y); vec2 p=vQ,q=vec2(k*p.x+s*p.y,k*p.y-s*p.x); float r=length(p),fw=fwidth(vQ.x)*1.2,L=vT.z; int t=int(vT.x+.5);
  vec3 c=vC.rgb; bool cl=CLARO>.5; if(cl&&t!=2&&t!=3&&t!=5&&t<8) c=tinte(c);
  if(t==0){ // punto de luz: núcleo y resplandor (desenfocado si está lejos)
    float n=smoothstep(.46+fw,.24-fw-vT.w*.24,r)*(1.-.55*vT.w),h=exp(-r*2.7),b=smoothstep(1.7,1.0,r);
    if(cl){ float a=min((exp(-r*r*mix(5.1,2.1,vT.w))*.55+n*.75)*b*L,1.); o=vec4(c*a,a); }
    else o=vec4((c*n*.95+vec3(.75,1.,1.)*exp(-r*r*16.)*.62*(1.-vT.w)+c*vec3(.42,.62,1.)*h*.85)*b*L,0.);
  }else if(t==1){ // destello de cuatro puntas
    vec2 a=abs(q); float x=max(1.-(sqrt(a.x)+sqrt(a.y))*.80,0.),g=exp(-r*r*26.); x=x*x*2.6; float b=smoothstep(1.6,1.,r);
    if(cl){ float u=min((x*1.5+g)*b,1.)*L; o=vec4(c*u,u); } else o=vec4((c*vec3(.55,.85,1.)*x*1.5+vec3(1.)*(x*x*.7+g*.7)+c*vec3(.30,.60,1.)*exp(-r*2.6)*.42)*b*L,0.);
  }else if(t==2){ // burbuja: cristal fino, azul por dentro, el filo cian y un lado violeta que se mueve
    float R=.92; if(r>1.05) discard; float a=smoothstep(R+fw,R-fw,r),x=min(r/R,1.),z=sqrt(max(1.-x*x,0.)); vec2 m=p/max(r,1e-3);
    float g=vC.w*6.2832+.35*T; vec2 vi=vec2(cos(g*.5-.8),sin(g*.5-.8)); float lv=smoothstep(.10,1.,dot(m,vi)),bo=pow(x,5.),fi=exp(-pow((z-.26)/.17,2.));
    vec3 k=mix(vec3(.030,.150,.50),vec3(.050,.330,.88),smoothstep(.25,.95,x))*(.55+.45*smoothstep(.9,-.8,p.y));
    vec3 cf=mix(vec3(.45,.93,1.),vec3(.86,.42,1.),lv); k=mix(k,cf,clamp(fi*.80+bo*.25,0.,1.));
    k+=mix(vec3(.10,.50,.95),vec3(.70,.25,.95),lv)*exp(-pow((x-.76)/.10,2.))*(.25+.45*smoothstep(-.2,-1.,dot(m,vec2(.6,.8))));
    // los reflejos del estudio: dos ventanas suaves arriba y una luz abajo
    vec2 h=p-vec2(-.36,.46); h=vec2(h.x*.78+h.y*.62,h.y*.78-h.x*.62); k+=vec3(.95,1.,1.)*exp(-dot(h*vec2(3.2,7.),h*vec2(3.2,7.)))*.85;
    vec2 h2=p-vec2(.52,.40); k+=vec3(.8,.97,1.)*exp(-dot(h2,h2)*46.)*.75; vec2 h3=p-vec2(-.40,-.52); k+=vec3(.75,.98,1.)*exp(-dot(h3,h3)*26.)*.70;
    o=vec4(k*a*L,a*.80*L);
  }else if(t==3){ // corazón
    float d=corazon(q*vec2(.72,.72)+vec2(0.,.02))/.72,a=smoothstep(fw,-fw,d); float br=smoothstep(.22,.0,length(q-vec2(-.30,.30)));
    o=vec4((c*(.85+.35*q.y)+br*.7)*a*L+c*exp(-max(d,0.)*5.)*.35*L*smoothstep(1.6,.8,r),a*.9*L);
  }else if(t==4){ // nota musical (una o dos corcheas)
    float d; if(vC.w<.5){ d=length((q-vec2(-.22,-.50))*mat2(.92,-.38,.38,.92)*vec2(.80,1.15))-.24; d=min(d,seg(q,vec2(-.01,-.42),vec2(-.01,.62),.060)); d=min(d,seg(q,vec2(.0,.60),vec2(.38,.28),.075)); }
    else { vec2 z=q-vec2(.05,0.); d=min(length((z-vec2(-.50,-.52))*mat2(.92,-.38,.38,.92)*vec2(.80,1.15)),length((z-vec2(.28,-.40))*mat2(.92,-.38,.38,.92)*vec2(.80,1.15)))-.21; d=min(d,min(seg(z,vec2(-.32,-.46),vec2(-.32,.48),.052),seg(z,vec2(.46,-.34),vec2(.46,.60),.052))); d=min(d,seg(z,vec2(-.32,.47),vec2(.46,.59),.095)); }
    float a=smoothstep(fw,-fw,d); float u=exp(-max(d,0.)*7.)*.45*L*smoothstep(1.6,.8,r); o=cl?vec4(c,1.)*max(a*L,u*.35):vec4(mix(c,vec3(1.),.35)*a*L*1.1+c*u,a*.85*L);
  }else if(t==5){ // confeti: un papelito que gira en el aire
    float g=cos(vC.w*6.2832+T*7.); vec2 z=abs(q)-vec2(.55,.34*abs(g)+.03); float d=max(z.x,z.y),a=smoothstep(fw,-fw,d); o=vec4(c*(.65+.55*abs(g))*a*L,a*L);
  }else if(t==6){ // zzz
    float d=min(min(seg(q,vec2(-.42,.45),vec2(.42,.45),.10),seg(q,vec2(.42,.45),vec2(-.42,-.45),.10)),seg(q,vec2(-.42,-.45),vec2(.42,-.45),.10)),a=smoothstep(fw,-fw,d);
    float u=exp(-max(d,0.)*6.)*.4*L*smoothstep(1.6,.8,r); o=cl?vec4(c,1.)*max(a*L,u*.35):vec4(c*a*L*1.1+c*u,a*.8*L);
  }else if(t==7){ // raya de velocidad
    float d=abs(q.y)*5.,a=exp(-d*d)*smoothstep(1.6,.0,abs(q.x)); o=cl?vec4(c,1.)*a*L:vec4(mix(c,vec3(1.),.4)*a*L,0.);
  }else if(t==9){ // una gota de su agua: igual que ella, y se estira por donde va
    float es=1.+vT.w; vec2 z=vec2(q.x/es,q.y*sqrt(es)); z.y*=1.+.35*vT.w*z.x; float R=.90,d=length(z)/R,h=fw/R; if(d>1.+h) discard; float a=smoothstep(1.+h,1.-h,d),nz=sqrt(max(1.-d*d,0.)),fi=max(.34,sqrt(5.*fw));
    vec3 k=mix(vec3(.016,.080,.42),vec3(.045,.36,.98),smoothstep(.25,.97,d))+vec3(.02,.20,.50)*smoothstep(.2,-.9,p.y)*.5; k=mix(k,mix(vec3(.55,.92,1.),vec3(.95,1.,1.),smoothstep(-.2,1.,dot(p,vec2(.55,.83)))),exp(-nz*nz/(fi*fi)*1.2)*.92);
    vec2 g=p-vec2(.26,.34); k+=vec3(.9,1.,1.)*exp(-dot(g,g)*34.)*.9; o=vec4(k*a,a*.94);
  }else{ // gotita (sudor o lágrima)
    vec2 z=q; z.y+=.12; float d=length(vec2(z.x,min(z.y,0.)))-.50; float e=mix(.50,.0,clamp(z.y/1.05,0.,1.)); d=z.y>0.?(abs(z.x)-e*sqrt(max(1.-z.y/1.05,0.)))*.8:d; float a=smoothstep(fw,-fw,d);
    o=vec4((mix(vec3(.25,.70,1.),vec3(.75,.97,1.),smoothstep(.3,-.5,q.y))+smoothstep(.16,.05,length(q-vec2(-.16,-.18)))*.8)*a*L,a*.9*L);
  }
  float m=smoothstep(0.,.10,1.-max(abs(gl_FragCoord.x*P[44].x*2.-1.),abs(gl_FragCoord.y*P[44].y*2.-1.))); o*=m; if(t!=3&&t!=5) o.rgb=tono(o.rgb);
}
"""

    // ------------------------------------------------------------------------------------------------ el suelo y el resplandor
    const val SUELO_VS = """
layout(location=0) in vec2 aQ;
#define SUELO P[45]
out vec2 vQ;
void main(){ vQ=aQ; gl_Position=camara(vec3(POS.x*.85+aQ.x*2.1,SUELO.x+aQ.y*.50,0.)); }
"""
    const val SUELO_FS = """
#define SUELO P[45]
#define SUE2 P[46]
in vec2 vQ;
out vec4 o;
void main(){
  vec2 p=vec2(vQ.x*2.1,vQ.y*2.1); float w=SUELO.z,r=length(p/vec2(1.,1.));
  // una luz plana en el suelo: ancha y azul, con el centro cian; más fuerte y más pequeña cuanto más cerca está
  float x=vQ.x*2.1/w,y=vQ.y/.30; float g=exp(-x*x*1.6-y*y*2.0),n=exp(-x*x*6.-y*y*13.);
  vec3 c=vec3(.022,.095,.72)*g*.95+vec3(.02,.46,.80)*n*.72;
  // los aros que se abren al caer
  float R=length(vec2(vQ.x*2.1,vQ.y*2.1*1.75)),f=(R-SUE2.x)*9.; c+=vec3(.20,.70,1.)*exp(-f*f)*SUE2.y*smoothstep(2.05,1.2,R);
  c*=smoothstep(1.,.65,abs(vQ.x))*smoothstep(1.,.6,abs(vQ.y));
  o=vec4(tono(c)*SUELO.y,0.);
}
"""
    const val HALO_VS = """
layout(location=0) in vec2 aQ;
out vec2 vQ;
void main(){ vQ=aQ; gl_Position=camara(vec3(POS.xy+aQ*2.2*TAM,POS.z-.9)); }
"""
    const val HALO_FS = """
in vec2 vQ;
out vec4 o;
void main(){ float r=length(vQ*vec2(1.,1.04))*2.2; float g=exp(-max(r-.55,0.)*2.7)*smoothstep(2.2,1.3,r);
  o=vec4(tono(mix(vec3(.020,.115,.52),ACENTO*.42,ACE*.45))*g*(.62+.55*PULSO+.20*ENERGIA)*P[33].w,0.); }
"""

    // ------------------------------------------------------------------------------------------------ la película
    const val PANT_VS = """
out vec2 vQ;
void main(){ vec2 p=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2)); vQ=p; gl_Position=vec4(p*2.-1.,0.,1.); }
"""
    /**
     * El resplandor (bloom): encoger y volver a crecer, suave. El color lleva solo lo que brilla; la transparencia, la
     * silueta entera: difuminada, es la luz azul que tiene pegada alrededor (así va con sus olas, sus brazos y sus gotas).
     */
    const val BAJA_FS = """
uniform sampler2D uA; uniform vec4 uCapa;
in vec2 vQ; out vec4 o;
void main(){ vec2 h=uCapa.xy; vec4 c=texture(uA,vQ)*4.+texture(uA,vQ-h)+texture(uA,vQ+h)+texture(uA,vQ+vec2(h.x,-h.y))+texture(uA,vQ-vec2(h.x,-h.y)); c*=.125;
  if(uCapa.z>.5){ float m=dot(c.rgb,vec3(.34,.56,.10)); c.rgb*=smoothstep(.50,1.05,m); } o=min(c,vec4(6.)); }
"""
    const val SUBE_FS = """
uniform sampler2D uA; uniform vec4 uCapa;
in vec2 vQ; out vec4 o;
void main(){ vec2 h=uCapa.xy; vec4 c=texture(uA,vQ+vec2(-h.x*2.,0.))+texture(uA,vQ+vec2(h.x*2.,0.))+texture(uA,vQ+vec2(0.,-h.y*2.))+texture(uA,vQ+vec2(0.,h.y*2.))
  +2.*(texture(uA,vQ+h*vec2(-1.,1.))+texture(uA,vQ+h)+texture(uA,vQ+h*vec2(1.,-1.))+texture(uA,vQ-h)); o=c/12.*vec4(uCapa.zzz,uCapa.w); }
"""
    /** Al final: la escena más su resplandor y el grano justo para que no haya escalones. */
    const val FIN_FS = """
uniform sampler2D uA,uB; uniform vec4 uCapa;
in vec2 vQ; out vec4 o;
void main(){
  vec4 c=texture(uA,vQ),b=texture(uB,vQ);
  // un punto más de nitidez, sin pasarse de lo que hay alrededor (nada de halos)
  { vec2 h=uCapa.xy; vec3 n=texture(uA,vQ+vec2(0.,h.y)).rgb,s=texture(uA,vQ-vec2(0.,h.y)).rgb,e=texture(uA,vQ+vec2(h.x,0.)).rgb,w=texture(uA,vQ-vec2(h.x,0.)).rgb,mi=min(min(n,s),min(e,w)),ma=max(max(n,s),max(e,w));
    c.rgb=clamp(c.rgb+(c.rgb*4.-n-s-e-w)*uCapa.z,min(mi,c.rgb)-.02,max(ma,c.rgb)+.05); }
  vec3 r=c.rgb+b.rgb*P[47].x; float al=clamp(c.a,0.,1.);
  // la luz pegada a su silueta: el color, según hacia dónde (medido en la imagen de Anderson); por dentro no se suma
  vec2 q=(vQ*2.-1.)/vec2(ESCX,ESCY)-POS.xy,m=q/max(length(q),.4); vec3 au=max(vec3(.060,.270,.700)+m.x*vec3(-.035,.050,.110)+m.y*vec3(-.040,-.035,-.090)-(m.x*m.x-m.y*m.y)*vec3(.0,.0,.050)+m.x*m.y*vec3(.050,.110,.100),0.);
  r+=tono(mix(au,ACENTO*.75,ACE*.40))*b.a*uCapa.w*2.*max(1.-c.a*1.07,0.)*(.80+.55*PULSO+.20*ENERGIA)*P[33].w;
  // hombro suave, color por color: lo muy brillante se va a blanco sin cortarse ni agrisarse
  { vec3 z=max(r-.86,0.); r=min(r,vec3(.86))+.14*(1.-exp(-z/.14)); }
  // un punto más de contraste y de color: azules hondos y luces limpias
  { vec3 z=clamp(r,0.,1.); r=mix(r,z*z*(3.-2.*z),.06); float g=dot(r,vec3(.30,.55,.15)); r=max(mix(vec3(g),r,1.03),0.); }
  // en modo claro, el resplandor también tapa un poco (si no, sobre blanco no se vería)
  float l=max(r.r,max(r.g,r.b)); al=max(al,clamp(l,0.,1.)*CLARO*.75);
  float bo=smoothstep(0.,.06,min(min(vQ.x,1.-vQ.x),min(vQ.y,1.-vQ.y))); r*=bo; al*=bo;
  float d=fract(sin(dot(gl_FragCoord.xy,vec2(12.9898,78.233)))*43758.5453)-.5;
  o=vec4(clamp(r+d/255.,0.,1.),al);
}
"""
    /** La textura de sedas y polvo: se dibuja una vez, al empezar (r: vetas, g: nubes, b: polvo, a: más vetas). */
    const val SEDA_FS = """
in vec2 vQ; out vec4 o;
vec2 h2(vec2 p,float m){ p=mod(p,m); p=vec2(dot(p,vec2(127.1,311.7)),dot(p,vec2(269.5,183.3))); return -1.+2.*fract(sin(p)*43758.5453); }
float gn(vec2 p,float m){ vec2 i=floor(p),f=fract(p),u=f*f*f*(f*(f*6.-15.)+10.);
  return mix(mix(dot(h2(i,m),f),dot(h2(i+vec2(1.,0.),m),f-vec2(1.,0.)),u.x),mix(dot(h2(i+vec2(0.,1.),m),f-vec2(0.,1.)),dot(h2(i+1.,m),f-1.),u.x),u.y); }
float fb(vec2 p,float m){ return gn(p,m)+.5*gn(p*2.,m*2.)+.25*gn(p*4.,m*4.)+.125*gn(p*8.,m*8.); }
float cr(vec2 p,float m){ float a=1.-abs(gn(p,m))*2.2,b=1.-abs(gn(p*2.+3.,m*2.))*2.2; return clamp(a*.7+b*.35,0.,1.); }
void main(){
  vec2 p=vQ*4.; vec2 w=vec2(fb(p+1.3,4.),fb(p+vec2(7.1,2.7),4.));
  float a=cr(p+w*.9,4.),g=.5+.6*fb(p+w*.5,4.),b=cr(p*1.0+vec2(2.,5.)+w.yx*1.3,4.);
  vec2 q=vQ*64.,i=floor(q),f=fract(q)-.5; float z=fract(sin(dot(mod(i,64.),vec2(41.3,289.1)))*45758.5),y=smoothstep(.42,.0,length(f-(vec2(fract(z*17.),fract(z*31.))-.5)*.5))*step(.80,z);
  o=vec4(a,clamp(g,0.,1.),y,b);
}
"""
}
