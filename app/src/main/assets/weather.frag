// GLES 2.0. Coordinates are in screen heights, +Y points up.
precision highp float;
uniform vec2 uResolution;
uniform float uTime;
// Clear, partly cloudy, cloudy, fog, drizzle, rain, shower, snow,
// snow shower, thunderstorm, unknown.
uniform float uMode;
uniform sampler2D uPlaceAtlas;
uniform float uPlace;

float hash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(.1031,.1030,.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x+q.y)*q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);
}

float mist(vec2 p) {
    mat2 turn = mat2(1.6,1.2,-1.2,1.6);
    float f = .55*noise(p);
    p = turn*p;
    f += .27*noise(p);
    p = turn*p;
    return f + .13*noise(p) + .05*noise(turn*p);
}

// Model a convex bead on the window. xy is the surface slope, z its
// coverage, w a narrow residual film above the moving contact line.
vec4 bead(vec2 uv, float density, float speed) {
    vec2 p = uv*density;
    float lane = hash(vec2(floor(p.x),density));
    float t = speed*uTime*(.45+lane);
    p.y += t+.14*sin(5.*t+lane*17.)+lane*45.;
    vec2 id = floor(p);
    float a = hash(id), b = hash(id+12.3);
    float falling = step(.01,speed);
    vec2 q = fract(p)-vec2(.23+.54*mix(a, .72*lane+.28*b,falling),.32+.16*b);
    q.x += falling*.036*sin(uv.y*95.+lane*14.);
    float r = .033+.133*a*a;
    q.y *= 1.-falling*.36;
    q.x *= 1.+falling*max(q.y,0.)*3.;
    vec2 n = q/r;
    float edge = length(n);
    float film = falling*(1.-smoothstep(.12,.4,abs(n.x)))*smoothstep(.4,1.,n.y)
               *(1.-smoothstep(.16,.32,q.y));
    return vec4(n,1.-smoothstep(.85,1.05,edge),film)*step(.28,b);
}

// Perspective projection of planes at increasing camera-space depths.
// All layers share a world-space down vector and wind.
float precipitation(vec2 uv, float depth, float wind, bool snow) {
    vec2 p = uv*depth;
    p.x += p.y*wind;
    if (snow) p.x += .035*sin(3.*p.y+uTime+depth);
    p *= snow ? vec2(10.,10.) : vec2(23.,3.6);
    float lane = hash(vec2(floor(p.x),depth));
    p.y += uTime*(snow ? 1.1 : 7.)*(.7+.6*lane)+lane*51.;
    vec2 id = floor(p);
    float h = hash(id);
    vec2 d = fract(p)-.5+vec2(h-.5,hash(id+6.)-.5)*.62;
    if (snow) return (1.-smoothstep(.002,.018+.034*h,length(d)))*h;
    float width = .017+.016*depth;
    return (1.-smoothstep(0.,width,abs(d.x))) *
           (1.-smoothstep(.0,.08+.11*h,abs(d.y)))*h;
}

// Defocused windows and their reflections across the water.
vec3 lights(vec2 uv, float scale) {
    vec2 grid = uv*scale;
    vec2 id = floor(grid);
    float seed = hash(id);
    vec2 p = fract(grid)-.5+.53*vec2(hash(id+3.)-.5,hash(id+8.)-.5);
    float r = length(p)/(.07+.13*seed);
    vec3 tint = mix(vec3(.27,.72,1.),vec3(1.,.54,.22),step(.48,hash(id-1.)));
    return tint*step(.58,seed)*(.98*exp(-r*r*1.8)+.21*exp(-r*r*.13)
            +.18*(1.-smoothstep(.65,1.1,r)));
}

void main() {
    vec2 uv = (gl_FragCoord.xy-uResolution*.5)/uResolution.y;
    float m = uMode;
    bool storm = m==9.;
    bool snow = m==7. || m==8.;
    bool wet = (m>=4. && m<=6.) || storm;
    bool sunny = m<2. || m==6. || m==8.;
    float strength = storm ? 1.35 : (m==4. ? .44 : (m==6. ? .76 : 1.));
    vec4 drop = vec4(0.);
    float film = 0.;
    if (wet) {
        vec4 big = bead(uv,16.,1.08);
        vec4 mid = bead(uv,38.,0.);
        vec4 small = bead(uv,83.,0.);
        drop = mid.z>small.z ? mid : small;
        if (big.z>drop.z && m!=4.) drop = big;
        film = m==4. ? 0. : big.w;
    }
    if (drop.z <= 0.) drop = vec4(0.);
    float nz = sqrt(max(.0,1.-dot(drop.xy,drop.xy)));
    vec3 normal = vec3(drop.xy,nz);
    vec2 p = uv - drop.xy*drop.z*(.028+.048*nz);
    bool newPair = uPlace > 2.5;
    float sun = newPair ? length(p-vec2(-.114,.31)) : length(p-vec2(uPlace==1. ? -.12 : (uPlace==2. ? .095 : .115),uPlace==2. ? .342 : (uPlace==1. ? .295 : .285)));
    vec3 sky = mix(vec3(.37,.53,.63),vec3(.055,.135,.235),smoothstep(-.14,.5,p.y));
    if (sunny) sky = mix(vec3(.94,.71,.5),vec3(.08,.4,.77),smoothstep(-.16,.46,p.y));
    vec2 ray = vec2(p.x,.67)/(max(.0,p.y+.18)+.32);
    vec2 field = ray*2.2+vec2(uTime*.047,0.);
    float clouds = mist(field+mist(field*.83));
    float cover = smoothstep(.24,.79,clouds);
    if (sunny) {
        cover = smoothstep(m==0. ? .68 : .43,.88,clouds);
        sky += vec3(1.,.77,.43)*(.05/(.045+sun)+1.-smoothstep(.024,.03,sun));
        sky = mix(sky,vec3(.98,.91,.8)-.29*cover,cover);
    } else {
        sky *= 1.18-.79*cover;
    }
    if (m==3.) sky = vec3(.49,.57,.62)+.15*mist(p*vec2(3.,18.)+uTime*.08);
    if (storm) sky *= vec3(.56,.56,.76);
    if (snow) sky += vec3(.16,.18,.21);
    if (m==10.) sky = vec3(.08,.14,.21);
    vec3 col;
    if (uPlace > .5) {
        // Separate the sky from the blue-hour plate before adding the weather.
        float aspect = uResolution.x/uResolution.y;
        vec2 st = vec2(.5+p.x/aspect,.5-p.y);
        st.y = (st.y-.3)*clamp(.5/aspect,.46,1.08)+.3;
        if (uPlace==1.) st.y -= .055;
        if (uPlace==4.) st.y -= .068;
        if (st.y>.56) st.y = .56+(st.y-.56)*.87;
        float water = uPlace==4. ? 0. : (uPlace==3. ? smoothstep(.48,.53,st.y) : smoothstep(.54,.61,st.y));
        st.x += water*.0035*(noise(st*vec2(13.,240.)+vec2(.0,uTime*.8))-.5);
        vec2 sampleAt = clamp(st,vec2(.004,.002),vec2(.996,.998));
        sampleAt.x = (sampleAt.x+mod(uPlace-1.,2.))*.5;
        vec3 plate = texture2D(uPlaceAtlas,sampleAt).rgb;
        float blue = min(plate.b-plate.g,plate.g-plate.r);
        float mask = smoothstep(.08,.144,blue)*(1.-smoothstep(.4,.5,st.y));
        if (newPair) {
            float key = plate.b-max(plate.r,plate.g);
            mask = smoothstep(.165,.26,key)*smoothstep(.29,.46,plate.b)
                 *(1.-smoothstep(.412,.45,st.y));
            mask = max(mask,1.-smoothstep(.035,.068,st.y));
        }
        if (uPlace==2.) mask *= 1.-smoothstep(.225,.252,st.y);
        if (uPlace==1. && abs(st.x-.818)<.014 && st.y>.105) mask *= .08;
        mask = max(mask,1.-smoothstep(.002,.04,st.y));
        if (m==2.) sky += vec3(.108,.135,.15)*(.48+cover);
        float brightness = dot(plate,vec3(.2126,.7152,.0722));
        vec3 stone = mix(plate,vec3(brightness), sunny ? .12 : .32);
        stone *= sunny ? vec3(1.1,1.06,1.) : vec3(.66,.78,.91);
        stone += sky*(1.-brightness)*(sunny ? .18 : .09);
        if (storm) stone *= vec3(.63,.66,.82);
        if (m==3.) stone = mix(stone,sky,.43+.22*cover);
        if (snow) stone = mix(stone,vec3(.74,.83,.91),.14);
        col = mix(stone,sky,mask);
        if (storm) {
            float phase = mod(uTime,8.);
            float flash = exp(-9.*phase)+.52*exp(-22.*abs(phase-.32));
            float boltX = (uPlace==1. || newPair ? -.105 : .105)+.09*(p.y-.3)
                      +.04*(noise(vec2(p.y*42.,1.))-.5)+.018*(noise(vec2(p.y*131.,4.))-.5);
            col += vec3(.68,.76,1.)*flash*mask*exp(-240.*abs(p.x-boltX));
        }
    } else {
    float horizon = -.218;
    float y = p.y-horizon;
    float ripple = y<0. ? (noise(p*vec2(35.,270.)+uTime*.83)-.5)*.035 : 0.;
    vec2 town = vec2(p.x+ripple,abs(y)*(y<0. ? .43 : 1.));
    float skyline = .024+.125*hash(vec2(floor(town.x*33.),7.));
    float building = 1.-smoothstep(skyline-.009,skyline+.009,town.y);
    vec3 city = mix(vec3(.045,.089,.145),sky,.13+.44*town.y);
    city += lights(town,54.)*.51 + lights(town,22.)*.66;
    col = mix(sky,city,building*(m==3. ? .21 : .92));
    col += .66*lights(town+vec2(.45,.023),18.)*(1.-smoothstep(.01,.055,town.y));
    col += lights(town+vec2(.23,.043),12.)*(1.-smoothstep(.01,.105,town.y));
    if (y<0.) col *= .61+.16*noise(p*vec2(25.,520.)+uTime);
    }
    if (storm) {
        float pulse = mod(uTime,8.);
        col += vec3(.33,.39,.63)*exp(-7.*pulse)*(.5+cover);
    }
    if (wet || snow) {
        float wind = snow ? .24 : (storm ? .31 : .112);
        float streaks = .63*precipitation(uv,.72,wind,snow)
                      + .43*precipitation(uv,1.4,wind,snow)
                      + .31*precipitation(uv,2.5,wind,snow)
                      + .22*precipitation(uv,4.6,wind,snow);
        col += vec3(.76,.9,1.)*streaks*strength*(snow ? 1.6 : 1.);
    }
    if (wet) {
        float glint = pow(max(0.,dot(normal,normalize(vec3(-.36,.58,.73)))),42.);
        float rim = pow(1.-nz,2.);
        float caustic = smoothstep(.24,.93,-normal.y);
        vec3 glass = col*(.45+.39*nz)+vec3(.74,.9,1.)*(glint+.47*caustic+.23*rim);
        col = mix(col,glass,drop.z)+film*.048;
    }
    col *= 1.-.75*dot(uv,uv);
    gl_FragColor = vec4(col,1.);
}
