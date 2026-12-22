#include <SDL.h>
#include <GL/gl.h>
#include <GL/glu.h>
#include <gl4esinit.h>
#include <android/log.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
#include <math.h>

#include <jni.h>
#define LOG(...) __android_log_print(ANDROID_LOG_INFO,"Te4Mobile",__VA_ARGS__)
extern int tengine_main(int,char**);
extern SDL_Window *__real_SDL_CreateWindow(const char*,int,int,int,int,Uint32);
SDL_Window *__wrap_SDL_CreateWindow(const char *title,int x,int y,int w,int h,Uint32 f){
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_PROFILE_MASK,SDL_GL_CONTEXT_PROFILE_ES);
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_MAJOR_VERSION,2);
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_MINOR_VERSION,0);
    SDL_GL_SetAttribute(SDL_GL_DEPTH_SIZE,16);
    SDL_DisplayMode mode;
    if(!SDL_GetCurrentDisplayMode(0,&mode)){ w=mode.w;h=mode.h; }
    return __real_SDL_CreateWindow(title,x,y,w,h,SDL_WINDOW_OPENGL|SDL_WINDOW_SHOWN|SDL_WINDOW_FULLSCREEN_DESKTOP);
}

// Avoid SDL's software-window renderer creating a second GL context.
// The engine reads only width, height and format from the window surface.
SDL_Surface *__wrap_SDL_GetWindowSurface(SDL_Window *window){
    static SDL_Surface info;
    if(!info.format) info.format=SDL_AllocFormat(SDL_PIXELFORMAT_RGBA32);
    SDL_GetWindowSize(window,&info.w,&info.h);
    info.pitch=info.w*4;
    return &info;
}
void mobileGL(void){
    if(!SDL_GL_GetCurrentContext()){
        LOG("No GLES context: %s",SDL_GetError());
        exit(3);
    }
    set_getprocaddress(SDL_GL_GetProcAddress);
    initialize_gl4es();
    SDL_GL_SetSwapInterval(1);
    LOG("GL %s, %s",glGetString(GL_VERSION),glGetString(GL_RENDERER));
}
__attribute__((visibility("default"))) int SDL_main(int argc,char **argv){
    static SDL_atomic_t entered;
    if(!SDL_AtomicCAS(&entered,0,1)){
        LOG("Refusing stale SDL/PhysFS session. Restart required.");
        return 1;
    }
    if(argc<3 || chdir(argv[1])){LOG("Invalid data directory"); return 1;}
    /* SDL's JNI trampoline frees each argv[i] after SDL_main returns. Never
       replace one of its allocations with a pointer to a string literal. */
    char *home=argv[2];
#if defined(TOME_LAB)
    static char lab_home[]="/data/data/org.tome.mobileqa/files/sweep-home";
    home=lab_home;
    if(access("/data/data/org.tome.mobileqa/files/sweep-home/fixture",F_OK)) return 1;
#elif defined(TOME_SWEEP)
    static char sweep_home[]="/data/data/org.tome.mobilelab/files/sweep-home";
    home=sweep_home;
    if(access("/data/data/org.tome.mobilelab/files/sweep-home/fixture",F_OK)) return 1;
#endif
    if(setenv("HOME",home,1)){LOG("Cannot set home");return 1;}
    setenv("LIBGL_ES","2",1);
    setenv("LIBGL_GL","21",1);
    SDL_SetHint(SDL_HINT_ORIENTATIONS,"LandscapeLeft LandscapeRight");
    SDL_SetHint(SDL_HINT_ANDROID_TRAP_BACK_BUTTON,"1");
    SDL_SetHint(SDL_HINT_TOUCH_MOUSE_EVENTS,"0");
    SDL_SetHint(SDL_HINT_MOUSE_TOUCH_EVENTS,"0");
    int logfd=argc>4?atoi(argv[4]):-1;
    if(logfd>=3){
        dup2(logfd,STDOUT_FILENO);
        dup2(logfd,STDERR_FILENO);
        close(logfd);
        setvbuf(stdout,NULL,_IOLBF,0);
    }
    char *args[]={"te4","--home",home,"--no-web","--no-steam","--ignore-window-change-pos",NULL,NULL};
    int n=6;
    if(argc>3 && !strcmp(argv[3],"safe")) args[n++]="--safe-mode";
    LOG("Launching in %s",argv[1]);

    return tengine_main(n,args);
}
const GLubyte *gluErrorString(GLenum e){
    static _Thread_local char msg[32];
    snprintf(msg,sizeof(msg),"GL error 0x%04x",e);
    return (const GLubyte*)msg;
}
struct GLUquadric {GLboolean uv; GLenum normals;};
GLUquadric *gluNewQuadric(void){return calloc(1,sizeof(GLUquadric));}
void gluDeleteQuadric(GLUquadric *q){free(q);}
void gluQuadricNormals(GLUquadric *q,GLenum mode){if(q)q->normals=mode;}
void gluQuadricTexture(GLUquadric *q,GLboolean on){if(q)q->uv=on;}
void gluSphere(GLUquadric *q,double r,int nx,int ny){
    if(!q||nx<3||ny<2)return;
    for(int y=0;y<ny;y++){
        glBegin(GL_TRIANGLE_STRIP);
        for(int x=0;x<=nx;x++){
            float u=(float)x/nx,angle=u*2*M_PI;
            for(int j=1;j>=0;j--){
                float v=(float)(y+j)/ny,b=(v-.5f)*M_PI;
                float a=sinf(angle)*cosf(b),c=cosf(angle)*cosf(b),z=sinf(b);
                if(q->normals!=GLU_NONE)glNormal3f(a,c,z);
                if(q->uv)glTexCoord2f(u,v);
                glVertex3f(a*r,c*r,z*r);
            }
        }
        glEnd();
    }
}



JNIEXPORT void JNICALL Java_org_tome_mobilelab_Game_shortcut(JNIEnv *env,jclass cls,jint code,jint mods){
    if(code<0 || code>=SDL_NUM_SCANCODES || !SDL_WasInit(SDL_INIT_EVENTS))return;
    SDL_Event ev={0};
    if(code==0){
        ev.type=SDL_TEXTINPUT;
        SDL_strlcpy(ev.text.text,">",sizeof(ev.text.text));
        SDL_PushEvent(&ev);
        return;
    }
    ev.key.keysym.scancode=(SDL_Scancode)code;
    ev.key.keysym.sym=SDL_GetKeyFromScancode((SDL_Scancode)code);
    ev.key.keysym.mod=mods;
    ev.type=SDL_KEYDOWN;
    ev.key.state=SDL_PRESSED;
    SDL_PushEvent(&ev);
    ev.type=SDL_KEYUP;
    ev.key.state=SDL_RELEASED;
    SDL_PushEvent(&ev);
}

// GLES requires constant initializers outside functions. Evaluate tick where used.
void __real_glShaderSourceARB(GLhandleARB,GLsizei,const GLcharARB **,const GLint *);
void __wrap_glShaderSourceARB(GLhandleARB shader,GLsizei count,const GLcharARB **src,const GLint *length){
    const char *decl="float time = tick / 30000.0;";
    const char *p=(count==1 && !length && src && *src)?strstr(*src,decl):NULL;
    if(!p){__real_glShaderSourceARB(shader,count,src,length);return;}
    const char *parts[]={*src,"\n#define time (tick / 30000.0)\n",p+strlen(decl)};
    GLint sizes[]={p-*src,strlen(parts[1]),strlen(parts[2])};
    __real_glShaderSourceARB(shader,3,parts,sizes);
}
JNIEXPORT void JNICALL Java_org_tome_mobilelab_Game_typeText(JNIEnv *env,jclass cls,jbyteArray bytes){
    int len=(*env)->GetArrayLength(env,bytes);
    if(len<1||len>4)return;
    SDL_Event ev={0};
    ev.type=SDL_TEXTINPUT;
    (*env)->GetByteArrayRegion(env,bytes,0,len,(jbyte*)ev.text.text);
    SDL_PushEvent(&ev);
}
