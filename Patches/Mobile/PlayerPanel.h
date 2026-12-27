/* The original skin draws on the game GL thread. Only a bounded, transparent
 * RGBA image goes to Android. No framebuffer readback from the visible map. */
#include <GL/gl.h>
#include <GL/glext.h>
#define PANEL_W 512
#define PANEL_H 2048
static SDL_SpinLock panel_lock;
/* Device-local HUD layout only. Coordinates are normalized to the game
 * viewport so engine mouse zones keep using the same coordinate space. */
static SDL_SpinLock hud_layout_lock;
static int hud_layout[3][7]={
    {1,100,1200,2200,90}, {1,100,180,180,100,0,0},{1,100,6700,1400,75,0,0}
};
JNIEXPORT void JNICALL Java_org_tome_mobilelab_Game_hudLayout(JNIEnv *env,jclass cls,
    jint id,jint visible,jint size,jint x,jint y,jint alpha,jint width,jint height){
    (void)env;(void)cls;if(id<0||id>=3)return;
    int v[]={visible?1:0,SDL_clamp(size,50,200),SDL_clamp(x,0,10000),SDL_clamp(y,0,10000),SDL_clamp(alpha,10,100),SDL_clamp(width,0,100),SDL_clamp(height,0,100)};
    SDL_AtomicLock(&hud_layout_lock);memcpy(hud_layout[id],v,sizeof v);SDL_AtomicUnlock(&hud_layout_lock);
}
static int hud_layout_query(lua_State *L){
    int id=luaL_checkint(L,1);if(id<0||id>=3)return luaL_error(L,"invalid HUD layout");
    int v[7];SDL_AtomicLock(&hud_layout_lock);memcpy(v,hud_layout[id],sizeof v);SDL_AtomicUnlock(&hud_layout_lock);
    int mask=SDL_AtomicGet(&hud_hidden);
    if(id==0&&(mask&128))v[0]=0;
    if(id==1&&(mask&32))v[0]=0;
    for(int i=0;i<7;i++)lua_pushinteger(L,v[i]);return 7;
}
// Layout is calculated once on the game thread for both Android paint and
// the engine's mouse zones. Each box is in logical game coordinates.
enum { PANEL_FIELDS=29, PANEL_SETTINGS=9 };
static int panel_settings[PANEL_SETTINGS];
static GLuint panel_fbo, panel_tex;
static SDL_GLContext panel_context;
static Uint32 panel_crc;
static int panel_w, panel_h, panel_gw, panel_gh;

JNIEXPORT void JNICALL Java_org_tome_mobilelab_Game_playerWindow(JNIEnv *env,jclass cls,
    jint size,jint x,jint y,jint hs,jint hx,jint hy,jint rs,jint rx,jint ry){
    (void)env;(void)cls;
    int values[PANEL_SETTINGS]={size,x,y,hs,hx,hy,rs,rx,ry};
    SDL_AtomicLock(&panel_lock);
    for(int i=0;i<PANEL_SETTINGS;i+=3){
        panel_settings[i]=values[i]>0?SDL_clamp(values[i],50,220):0;
        panel_settings[i+1]=SDL_clamp(values[i+1],0,10000);
        panel_settings[i+2]=SDL_clamp(values[i+2],-1,10000);
    }
    SDL_AtomicUnlock(&panel_lock);
}
static int corner_settings[6],corner_visible[2];
static Uint32 corner_hash[2];
JNIEXPORT void JNICALL Java_org_tome_mobilelab_Game_cornerLayout(JNIEnv *env,jclass cls,jint a,jint b,jint c,jint d,jint e,jint f){
    int v[]={a,b,c,d,e,f};
    SDL_AtomicLock(&panel_lock);
    memcpy(corner_settings,v,sizeof v);
    SDL_AtomicUnlock(&panel_lock);
}
static int panel_send(int channel,int w,int h,int gw,int gh,const void *bytes,
                      const jint *boxes,const char *text,size_t count){
    JNIEnv *env=SDL_AndroidGetJNIEnv();
    if(!env || (*env)->PushLocalFrame(env,8)<0)return 0;
    int ok=0;
    jobject activity=mobile_game_window(env);
    if(activity){
        jclass cls=(*env)->GetObjectClass(env,activity);
        jmethodID publish=cls?(*env)->GetMethodID(env,cls,channel==1?"publishMinimap":channel==2?"publishToolbar":"publishPlayerWindow","(IIII[I[B[B)V"):NULL;
        if(publish){
            jbyteArray a=bytes?(*env)->NewByteArray(env,w*h*4):NULL;
            if(a)(*env)->SetByteArrayRegion(env,a,0,w*h*4,(const jbyte*)bytes);
            jintArray geom=boxes&&a&&!(*env)->ExceptionCheck(env)?(*env)->NewIntArray(env,PANEL_FIELDS):NULL;
            if(geom)(*env)->SetIntArrayRegion(env,geom,0,PANEL_FIELDS,boxes);
            jbyteArray title=text&&geom&&!(*env)->ExceptionCheck(env)?(*env)->NewByteArray(env,count):NULL;
            if(title)(*env)->SetByteArrayRegion(env,title,0,count,(const jbyte*)text);
            if(!(*env)->ExceptionCheck(env)&&(!bytes||(a&&geom&&title))){
                (*env)->CallVoidMethod(env,activity,publish,w,h,gw,gh,geom,title,a);
                ok=!(*env)->ExceptionCheck(env);
            }
        }
    }
    if((*env)->ExceptionCheck(env)){
        (*env)->ExceptionDescribe(env);(*env)->ExceptionClear(env);
        SDL_LogError(SDL_LOG_CATEGORY_APPLICATION,"Player window transfer failed");
    }
    (*env)->PopLocalFrame(env,NULL);
    return ok;
}
static void panel_hide(void){
    if(panel_w)panel_send(0,0,0,0,0,NULL,NULL,NULL,0);
    panel_w=panel_h=0;
}
static int panel_prepare(void){
    SDL_GLContext context=SDL_GL_GetCurrentContext();
    if(!context)return 0;
    if(context!=panel_context || (panel_fbo && (!glIsFramebuffer(panel_fbo)||!glIsTexture(panel_tex)))){
        panel_context=context;panel_tex=panel_fbo=0;
    }
    if(!panel_fbo){
        GLint limit=0,prev=0;
        glGetIntegerv(GL_MAX_TEXTURE_SIZE,&limit);
        if(limit<PANEL_H)return 0;
        glGetIntegerv(GL_TEXTURE_BINDING_2D,&prev);
        glGenTextures(1,&panel_tex);
        if(!panel_tex)return 0;
        glBindTexture(GL_TEXTURE_2D,panel_tex);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,PANEL_W,PANEL_H,0,GL_RGBA,GL_UNSIGNED_BYTE,NULL);
        glBindTexture(GL_TEXTURE_2D,prev);
        glGenFramebuffers(1,&panel_fbo);
        if(!panel_fbo){glDeleteTextures(1,&panel_tex);panel_tex=0;return 0;}
        glBindFramebuffer(GL_FRAMEBUFFER,panel_fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,panel_tex,0);
    }else glBindFramebuffer(GL_FRAMEBUFFER,panel_fbo);
    if(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE)return 1;
    glDeleteFramebuffers(1,&panel_fbo);glDeleteTextures(1,&panel_tex);
    panel_fbo=panel_tex=0;return 0;
}
static int panel_render(lua_State *L){
    if(lua_gettop(L)==0){
        int values[PANEL_SETTINGS];
        SDL_AtomicLock(&panel_lock);
        memcpy(values,panel_settings,sizeof values);
        SDL_AtomicUnlock(&panel_lock);
        for(int i=0;i<PANEL_SETTINGS;++i)lua_pushinteger(L,values[i]);
        return PANEL_SETTINGS;
    }
    if(lua_type(L,1)==LUA_TSTRING && !strcmp(lua_tostring(L,1),"corners")){
        int v[6];
        SDL_AtomicLock(&panel_lock);
        memcpy(v,corner_settings,sizeof v);
        SDL_AtomicUnlock(&panel_lock);
        for(int i=0;i<6;i++)lua_pushinteger(L,v[i]);
        return 6;
    }
    int channel=luaL_optint(L,4,0);
    if(channel<0||channel>2)return luaL_error(L,"invalid HUD channel");
    if(!lua_toboolean(L,1)){
        if(!channel)panel_hide();
        else if(corner_visible[channel-1]&&panel_send(channel,0,0,0,0,NULL,NULL,NULL,0))corner_visible[channel-1]=0;
        return 0;
    }
    luaL_checktype(L,1,LUA_TFUNCTION);
    int gw=luaL_checkint(L,2),gh=luaL_checkint(L,3);
    if(gw<1||gh<1||gw>32768||gh>32768)return luaL_error(L,"invalid player window geometry");
    GLint parent=0,viewport[4],matrix=0,scissor[4],pack=0;
    GLfloat clear[4];
    GLboolean clipped=glIsEnabled(GL_SCISSOR_TEST);
    glGetIntegerv(GL_FRAMEBUFFER_BINDING,&parent);
    if(!panel_prepare()){
        glBindFramebuffer(GL_FRAMEBUFFER,parent);
        SDL_LogError(SDL_LOG_CATEGORY_APPLICATION,"Player window unavailable, restoring game HUD");
        lua_pushboolean(L,0);return 1;
    }
    glGetIntegerv(GL_VIEWPORT,viewport);
    glGetIntegerv(GL_MATRIX_MODE,&matrix);
    glGetIntegerv(GL_SCISSOR_BOX,scissor);
    glGetIntegerv(GL_PACK_ALIGNMENT,&pack);
    glGetFloatv(GL_COLOR_CLEAR_VALUE,clear);
    glViewport(0,0,PANEL_W,PANEL_H);
    glMatrixMode(GL_PROJECTION);glPushMatrix();glLoadIdentity();
    glOrtho(0,PANEL_W,PANEL_H,0,-1001,1001);
    glMatrixMode(GL_MODELVIEW);glPushMatrix();glLoadIdentity();
    glDisable(GL_SCISSOR_TEST);
    glClearColor(0,0,0,0);glClear(GL_COLOR_BUFFER_BIT);
    // Android Canvas expects premultiplied RGB and source-over alpha.
    glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA,GL_ONE,GL_ONE_MINUS_SRC_ALPHA);
    lua_pushvalue(L,1);lua_pushinteger(L,PANEL_H);
    int error=lua_pcall(L,1,6,0);
    int w=error?0:lua_tointeger(L,-6),h=error?0:lua_tointeger(L,-5);
    unsigned char *pixels=NULL;
    if(w>=1&&w<=PANEL_W&&h>=1&&h<=PANEL_H){
        pixels=calloc((size_t)w*h,4);
        if(pixels){
            glPixelStorei(GL_PACK_ALIGNMENT,4);
            glReadPixels(0,PANEL_H-h,w,h,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
        }
    }
    glPixelStorei(GL_PACK_ALIGNMENT,pack);
    glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
    glMatrixMode(GL_MODELVIEW);glPopMatrix();
    glMatrixMode(GL_PROJECTION);glPopMatrix();glMatrixMode(matrix);
    glBindFramebuffer(GL_FRAMEBUFFER,parent);
    glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
    glClearColor(clear[0],clear[1],clear[2],clear[3]);
    glScissor(scissor[0],scissor[1],scissor[2],scissor[3]);
    if(clipped)glEnable(GL_SCISSOR_TEST);else glDisable(GL_SCISSOR_TEST);
    if(error)return lua_error(L);
    // Measure the real alpha bounds, not the atlas padding. Use the existing
    // bottom-up readback once, even on skins with a taller air or shield row.
    if(pixels && lua_isfunction(L,-1)){
        int header=lua_tointeger(L,-4),top=lua_tointeger(L,-3),end=lua_tointeger(L,-2);
        int life=0,other=0,bottom=0;
        for(int y=h-1;y>=0&&y>=header;--y){
            int *limit=y>=top&&y<end?&life:&other;
            const unsigned char *row=pixels+(size_t)(h-1-y)*w*4;
            for(int x=w-1;x>=*limit;--x)if(row[x*4+3]>6){
                *limit=x+1;
                if(!bottom)bottom=y+1;
                break;
            }
        }
        lua_pushinteger(L,life);lua_pushinteger(L,other);lua_pushinteger(L,bottom);
        if(lua_pcall(L,3,2,0)){free(pixels);return lua_error(L);}
    }
    int ok=0;
    size_t count=0;
    const char *text=lua_tolstring(L,-1,&count);
    if(pixels && lua_istable(L,-2) && text && count<=4096){
        jint boxes[PANEL_FIELDS];
        for(int i=0;i<PANEL_FIELDS;++i){
            lua_rawgeti(L,-2,i+1);
            boxes[i]=lua_tointeger(L,-1);lua_pop(L,1);
        }
        Uint32 hash=crc32(0,pixels,w*h*4);
        hash=crc32(hash,(const unsigned char*)boxes,sizeof boxes);
        hash=crc32(hash,(const unsigned char*)text,count);
        int visible=0;
        for(int i=3;i<w*h*4;i+=4)if(pixels[i]){visible=1;break;}
        if(channel){
            int i=channel-1;
            hash=crc32(hash,(const unsigned char*)&gw,sizeof gw);
            hash=crc32(hash,(const unsigned char*)&gh,sizeof gh);
            ok=visible&&((corner_visible[i]&&corner_hash[i]==hash)||
                panel_send(channel,w,h,gw,gh,pixels,boxes,text,count));
            if(ok){corner_visible[i]=1;corner_hash[i]=hash;}
        }else{
        ok=visible && ((panel_w==w&&panel_h==h&&panel_crc==hash&&panel_gw==gw&&panel_gh==gh)
            ||panel_send(0,w,h,gw,gh,pixels,boxes,text,count));
        if(ok){panel_w=w;panel_h=h;panel_crc=hash;panel_gw=gw;panel_gh=gh;}
        }
    }
    free(pixels);
    if(!ok)SDL_LogError(SDL_LOG_CATEGORY_APPLICATION,"Player window unavailable, restoring game HUD (%dx%d)",w,h);
    lua_pushboolean(L,ok);return 1;
}
