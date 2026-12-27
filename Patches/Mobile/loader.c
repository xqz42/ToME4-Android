#include <SDL.h>
#include <jni.h>
#include <android/log.h>
#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include <math.h>
#include "lua.h"
#include "lauxlib.h"
#include "physfs.h"
#include "zlib.h"
#ifdef TOME_LAB
#include <unistd.h>
#include <errno.h>
#include <sys/stat.h>
#include <fcntl.h>
/* No external or intent-provided paths. Only private files written by the
   lab UID via a local run-as connection. Never link into release builds. */
#define LAB_FILES "/data/data/org.tome.mobileqa/files/"
static int lab_append(char **buf, size_t *size){
    int fd=open(LAB_FILES "sweep.lua",O_RDONLY|O_NOFOLLOW|O_CLOEXEC);
    if(fd<0) return 0;
    struct stat st;
    if(fstat(fd,&st) || !S_ISREG(st.st_mode) || (st.st_mode & 077) ||
       st.st_uid!=getuid() || st.st_nlink!=1 || st.st_size<1 || st.st_size>4194304){
        close(fd); return 0;
    }
    size_t n=(size_t)st.st_size;
    char *next=realloc(*buf,*size+n+1);
    if(!next){close(fd);return 0;}
    *buf=next;
    next[(*size)++]='\n';
    char *dest=next+*size;
    size_t pos=0;
    while(pos<n){
        ssize_t received=read(fd,dest+pos,n-pos);
        if(received<1){close(fd);return 0;}
        pos+=(size_t)received;
    }
    close(fd);
    if(dest[0]==27 || memchr(dest,0,n))return 0;
    *size+=n;
    printf("[Lab] private sweep bytes=%zu crc=%08lx\n",n,(unsigned long)crc32(0,(Bytef*)dest,n));
    return 1;
}
/* Called only on the game thread, and only in the private, signed QA build.
   A ticket is consumed once, never inherited by another process. No script
   path, command line, socket, JavaScript interface or intent is accepted. */
static int lab_poll(lua_State *L){
    static Uint32 next_poll;
    Uint32 now=SDL_GetTicks();
    if((Sint32)(now-next_poll)<0) return 0;
    next_poll=now+80;
    int fd=open(LAB_FILES "hot.request",O_RDONLY|O_NOFOLLOW|O_CLOEXEC|O_NONBLOCK);
    if(fd<0){
        if(errno!=ENOENT) return luaL_error(L,"private request open failed");
        return 0;
    }
    struct stat st;
    int valid=!fstat(fd,&st) && S_ISREG(st.st_mode) && !(st.st_mode&077) &&
        st.st_uid==getuid() && st.st_nlink==1 && st.st_size>0 && st.st_size<131072;
    char *ticket=valid?malloc((size_t)st.st_size+1):NULL;
    size_t done=0;
    while(ticket && done<(size_t)st.st_size){
        ssize_t n=read(fd,ticket+done,st.st_size-done);
        if(n<0 && errno==EINTR)continue;
        if(n<=0)break;
        done+=(size_t)n;
    }
    close(fd);
    if(unlink(LAB_FILES "hot.request") || !ticket || done!=(size_t)st.st_size ||
       memchr(ticket,0,done)){
        free(ticket);
        return luaL_error(L,"invalid private lab ticket");
    }
    ticket[done]=0;
    unsigned long expected=0;
    int pid=0,offset=0;
    char nonce[33];
    if(sscanf(ticket,"%d %32[0-9a-f] %8lx%n",&pid,nonce,&expected,&offset)!=3 ||
       strlen(nonce)!=32 || pid!=getpid() || ticket[offset]!='\n'){
        free(ticket);
        return luaL_error(L,"stale or malformed private lab ticket");
    }
    const char *plan=ticket+offset+1;
    if((strncmp(plan,"LAB_",4)&&strncmp(plan,"PAIR_",5)&&strncmp(plan,"CHECK_",6)&&
        strncmp(plan,"POWER_",6)&&strncmp(plan,"VARIANT_",8)&&strncmp(plan,"ZONEITEM_",9)) ||
        plan[strspn(plan,"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ_0123456789~@.!,:+-")]){
        free(ticket);
        return luaL_error(L,"unsupported private lab plan");
    }
    char *buf=NULL;
    size_t len=0;
    if(!lab_append(&buf,&len) || expected!=crc32(0,(Bytef*)buf+1,len-1)){
        free(buf);free(ticket);
        return luaL_error(L,"private script digest mismatch");
    }
    printf("[Hot] BEGIN %s %08lx %d\n",nonce,expected,pid);
    fflush(stdout);
    int result=luaL_loadbuffer(L,buf+1,len-1,"@lab/sweep.lua");
    free(buf);
    if(result){free(ticket);return lua_error(L);}
    luaL_checktype(L,1,LUA_TTABLE);
    lua_pushvalue(L,1);
    lua_setfenv(L,-2);
    lua_pushstring(L,plan);
    lua_pushstring(L,nonce);
    free(ticket);
    return 3;
}
#endif

typedef struct { const char *path; size_t size; unsigned crc; const char *prefix; } Rule;
static const Rule patches[]={
#include "mobile_rules.inc"
};
static SDL_atomic_t relay,mapReady,moveBudget;
/* Keep the UI owner alive until SDL joins. An old Activity must never
 * release a newer one. Callers hold only a local reference during dispatch. */
static SDL_SpinLock window_lock;
static jobject window_owner;
JNIEXPORT void JNICALL Java_org_tome_mobilelab_Game_bindGameWindow(JNIEnv *env,jobject self,jboolean attach){
    jobject replacement=attach?(*env)->NewGlobalRef(env,self):NULL;
    if(attach&&!replacement)return;
    SDL_AtomicLock(&window_lock);
    jobject old=window_owner;
    if(attach||(*env)->IsSameObject(env,old,self))window_owner=replacement;
    else old=NULL;
    SDL_AtomicUnlock(&window_lock);
    if(old)(*env)->DeleteGlobalRef(env,old);
}
static jobject mobile_game_window(JNIEnv *env){
    SDL_AtomicLock(&window_lock);
    jobject local=window_owner?(*env)->NewLocalRef(env,window_owner):NULL;
    SDL_AtomicUnlock(&window_lock);
    return local;
}
#include "skill-icons.h"
#include "PlayerPanel.h"
static int call_android_ui(lua_State*,const char*);
static int sheet_route(lua_State *L){
 const char *methods[]={"leaveClassic","enterClassic","openTalentSheet"};
 int index=luaL_checkint(L,1);
 return index>=0 && index<=2 ? call_android_ui(L,methods[index]) : 0;
}
static int bag_sizes(lua_State *L){
 JNIEnv *env=SDL_AndroidGetJNIEnv();
 int packed=25700;
 if(env && (*env)->PushLocalFrame(env,4)==0){
    jobject a=mobile_game_window(env);
    jclass c=a?(*env)->GetObjectClass(env,a):NULL;
    jmethodID m=c?(*env)->GetMethodID(env,c,"inventorySizes","()I"):NULL;
    if(m)packed=(*env)->CallIntMethod(env,a,m);
    if((*env)->ExceptionCheck(env)){
        (*env)->ExceptionDescribe(env);(*env)->ExceptionClear(env);packed=25700;
    }
    (*env)->PopLocalFrame(env,NULL);
 }
 lua_pushinteger(L,packed>>8);lua_pushinteger(L,packed&255);return 2;
}
static int bag_state(lua_State *L){return call_android_ui(L,lua_toboolean(L,1)?"enterBag":"leaveBag");}
#include "Sheet.h"
#include "BumpMode.h"
/* UI -> game: 1 = automatic, otherwise (rows << 8) | size.
 * -1 only reads the last size actually rendered. Never access Lua from UI. */
static SDL_atomic_t toolbar_request,toolbar_actual;
JNIEXPORT jint JNICALL Java_org_tome_mobilelab_Game_skillBar(JNIEnv *env,jclass cls,jint value){
    (void)env; (void)cls;
    unsigned size=value&255,rows=(unsigned)value>>8;
    if(value==1||(size>=32&&size<=64&&rows>=1&&rows<=4))
        SDL_AtomicSet(&toolbar_request,value);
    return SDL_AtomicGet(&toolbar_actual);
}
static int skill_bar(lua_State *L){
    if(lua_isnumber(L,1))SDL_AtomicSet(&toolbar_actual,(int)lua_tointeger(L,1));
    lua_pushinteger(L,SDL_AtomicGet(&toolbar_request));
    return 1;
}
static SDL_SpinLock camera_lock;
typedef struct {
    double start_x,start_y,end_x,end_y,scale;
    int pending,center;
} camera_motion;
static camera_motion camera_queue;
/* The Android UI and SDL/Lua run on different threads. Never pair the
 * translation from one sample with the scale from the next one. */
JNIEXPORT jboolean JNICALL Java_org_tome_mobilelab_Game_camera(JNIEnv *env,jclass cls,
    jfloat x0,jfloat y0,jfloat x1,jfloat y1,jfloat factor,jboolean center){
    (void)env; (void)cls;
    if(!isfinite(x0)||!isfinite(y0)||!isfinite(x1)||!isfinite(y1)||
       !isfinite(factor)||factor<=0)return JNI_FALSE;
    SDL_AtomicLock(&camera_lock);
    int ready=SDL_AtomicGet(&mapReady);
    if(ready){
        camera_motion *p=&camera_queue;
        if(center){
            *p=(camera_motion){.center=1,.scale=1};
        }else if(!p->center && (x0!=x1 || y0!=y1 || factor!=1)){
            if(!p->pending){
                *p=(camera_motion){x0,y0,x0,y0,1,1,0};
            }
            p->end_x=x1+(p->end_x-x0)*factor;
            p->end_y=y1+(p->end_y-y0)*factor;
            p->scale*=factor;
            if(!isfinite(p->end_x)||!isfinite(p->end_y)||!isfinite(p->scale))
                *p=(camera_motion){0};
        }
    }
    SDL_AtomicUnlock(&camera_lock);
    return ready?JNI_TRUE:JNI_FALSE;
}
extern void Java_org_tome_mobilelab_Game_shortcut(JNIEnv *,jclass,jint,jint);
JNIEXPORT jboolean JNICALL Java_org_tome_mobilelab_Game_move(JNIEnv *env,jclass cls,jint code){
    if(code<SDL_SCANCODE_KP_1||code>SDL_SCANCODE_KP_9||!SDL_AtomicGet(&mapReady))
        return JNI_FALSE;
    /* One physical step per presented game cycle, no timer backlog while
     * loading or paused. Dialogs revoke the budget at the next display. */
    if(SDL_AtomicCAS(&moveBudget,1,0)&&!SDL_HasEvent(SDL_KEYDOWN))
        Java_org_tome_mobilelab_Game_shortcut(env,cls,code,0);
    return JNI_TRUE;
}
static int camera(lua_State *L){
    int ready=lua_toboolean(L,1);
    SDL_AtomicLock(&camera_lock);
    SDL_AtomicSet(&mapReady,ready);
    SDL_AtomicSet(&moveBudget,ready);
    camera_motion motion=camera_queue;
    camera_queue=(camera_motion){0};
    SDL_AtomicUnlock(&camera_lock);
    if(!ready||(!motion.pending&&!motion.center))return 0;
    lua_pushnumber(L,motion.start_x);
    lua_pushnumber(L,motion.start_y);
    lua_pushnumber(L,motion.end_x);
    lua_pushnumber(L,motion.end_y);
    lua_pushnumber(L,motion.scale);
    lua_pushboolean(L,motion.center);
    return 6;
}
JNIEXPORT jint JNICALL Java_org_tome_mobilelab_Game_relayState(JNIEnv *env,jclass cls){
    (void)env; (void)cls;
    return SDL_AtomicGet(&relay);
}
static int mobile_link;
#include "Developer.h"
static SDL_atomic_t mobile_authed;
static SDL_atomic_t link_phase;
static SDL_atomic_t login_field;
#include "ProfileGate.h"
JNIEXPORT jint JNICALL Java_org_tome_mobilelab_Game_profileInput(JNIEnv *env,jclass cls){
    (void)env; (void)cls;
    return SDL_AtomicGet(&login_field);
}
static int select_login_field(lua_State *L){
    int field=lua_tointeger(L,1);
    SDL_AtomicSet(&login_field,field==1||field==2?field:0);
    return 0;
}
JNIEXPORT jint JNICALL Java_org_tome_mobilelab_Game_profileState(JNIEnv *env,jclass cls){
    (void)env; (void)cls;
    return SDL_AtomicGet(&link_phase);
}
static int session_status(lua_State *L){
    if(!(mobile_network_generation()&1)){lua_pushboolean(L,0);return 1;}
    if(lua_isboolean(L,1))SDL_AtomicSet(&mobile_authed,lua_toboolean(L,1));
    if(lua_type(L,1)==LUA_TNUMBER){
        int code=lua_tointeger(L,1);
        static const char *const names[]={"starting","connected","FACT decoded","authenticated",
                                           "push connected","disconnected","login rejected","push unavailable","anonymous idle",
                                           "server unavailable"};
        if(code>=0 && code<(int)(sizeof(names)/sizeof(*names)) &&
           SDL_AtomicSet(&link_phase,code)!=code)
            __android_log_print(ANDROID_LOG_INFO,"Te4Profile","%s",names[code]);
    }
    lua_pushboolean(L,SDL_AtomicGet(&mobile_authed));
    return 1;
}
void mobile_install_vm(lua_State *L){
    SDL_AtomicSet(&login_field,0);
#if !defined(TOME_LAB) && !defined(TOME_SWEEP)
    static int selected;
    if(!selected){
        const char *value=SDL_getenv("TOME_ANDROID_PROFILE");
        mobile_link=value&&!strcmp(value,"2")?2:value&&!strcmp(value,"1")?1:0;
        selected=1;
        printf("[Mobile] game profile mode=%d\n",mobile_link);
    }
#endif
#if defined(TOME_SWEEP) || defined(TOME_LAB)
#ifdef TOME_LAB
    FILE *plan=fopen(LAB_FILES "sweep-home/fixture","r");
#else
    FILE *plan=fopen("/data/data/org.tome.mobilelab/files/sweep-home/fixture","r");
#endif
    if(plan){
#ifdef TOME_LAB
        size_t capacity=131072;
#else
        size_t capacity=4096;
#endif
        char *list=malloc(capacity);
        if(list && fgets(list,(int)capacity,plan) && fgetc(plan)==EOF){
            lua_pushstring(L,list);
            lua_setglobal(L,"__sweepPlan");
#ifdef TOME_LAB
            if(!strcmp(list,"LAB_hot\n")){
                lua_pushcfunction(L,lab_poll); lua_setglobal(L,"__labPoll");
#ifdef TOME_LAB_OBSERVER
                extern void lab_register_observer(lua_State *);
                lab_register_observer(L);
#endif
            }
#endif
        }
        free(list);
        fclose(plan);
    }
#endif
    SDL_AtomicLock(&camera_lock);
    SDL_AtomicSet(&mapReady,0);
    SDL_AtomicSet(&moveBudget,0);
    camera_queue=(camera_motion){0};
    SDL_AtomicUnlock(&camera_lock);
    lua_pushcfunction(L,camera); lua_setglobal(L,"__mobileCamera");
    bump_sync(0,1);
    dev_update(0,1);
    lua_pushcfunction(L,developer_menu); lua_setglobal(L,"__tomeDeveloper");
    lua_pushcfunction(L,bump_mode); lua_setglobal(L,"__mobileBumpMode");
    SDL_AtomicSet(&toolbar_actual,0);
    lua_pushcfunction(L,skill_bar); lua_setglobal(L,"__mobileSkillBar");
    skill_publish(0,0,NULL);
    lua_pushcfunction(L,skill_icon); lua_setglobal(L,"__mobileSkillIcon");
    lua_pushcfunction(L,sheet_route);lua_setglobal(L,"__mobileSheetRoute");lua_pushcfunction(L,bag_sizes);lua_setglobal(L,"__mobileBagSizes");lua_pushcfunction(L,bag_state);lua_setglobal(L,"__mobileBag");lua_pushcfunction(L,sheet_poll);lua_setglobal(L,"__mobileSheet");
    lua_pushcfunction(L,skill_hud); lua_setglobal(L,"__mobileHud");
    lua_pushcfunction(L,hud_layout_query); lua_setglobal(L,"__mobileHudLayout");
    panel_hide();
    lua_pushcfunction(L,panel_render); lua_setglobal(L,"__mobilePlayerWindow");
    lua_pushcfunction(L,skill_bindings); lua_setglobal(L,"__mobileSkillBindings");
#ifdef TOME_CONTINUOUS_CAMERA
    lua_pushboolean(L,1); lua_setglobal(L,"__mobileSmoothMap");
#endif
    SDL_AtomicSet(&relay,0);
    static const char code[]=MOBILE_VM;
    if(luaL_loadbuffer(L,code,sizeof(code)-1,"@mobile/coroutine.lua") || lua_pcall(L,0,0,0)){
        SDL_AtomicSet(&relay,-1);
        fprintf(stderr,"[Mobile] coroutine startup failed: %s\n",lua_tostring(L,-1));
        lua_pop(L,1);
        return;
    }
    SDL_AtomicSet(&relay,1);
#if defined(TOME_LUAJIT21) || defined(TOME_COCO)
    printf("[Mobile] native protected calls ready\n");
#else
    printf("[Mobile] coroutine relay v2 startup PASS\n");
#endif
}
/* Only the fixed destinations below. Lua supplies no URL or user data. */
static int call_android_ui(lua_State *L,const char *method){
    JNIEnv *env=SDL_AndroidGetJNIEnv();
    if(!env || (*env)->PushLocalFrame(env,4)<0)
        return luaL_error(L,"Android UI unavailable");
    jobject activity=mobile_game_window(env);
    jclass cls=activity?(*env)->GetObjectClass(env,activity):NULL;
    jmethodID open=cls?(*env)->GetMethodID(env,cls,method,"()V"):NULL;
    if(open)(*env)->CallVoidMethod(env,activity,open);
    int failed=(*env)->ExceptionCheck(env);
    const char *stage=!activity?"no Game owner":!cls?"class lookup":!open?"method lookup":"Java callback";
    if(failed){
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
    (*env)->PopLocalFrame(env,NULL);
    if(!open||failed){
        __android_log_print(ANDROID_LOG_ERROR,"ToME","UI %s failed: %s",method,stage);
        return luaL_error(L,"Unable to open Android UI %s (%s)",method,stage);
    }
    return 0;
}
#include "TouchGround.h"
static int open_official_site(lua_State *L){return call_android_ui(L,"openOfficialAccount");}
static int open_registration(lua_State *L){return call_android_ui(L,"openOfficialRegistration");}
static int open_official_mods(lua_State *L){
    const char *action=lua_type(L,1)==LUA_TSTRING?lua_tostring(L,1):NULL;
    return call_android_ui(L,"openOfficialMods");
}
static int write_error(lua_State *L){
    size_t n;
    const char *bytes=luaL_checklstring(L,1,&n);
    JNIEnv *env=SDL_AndroidGetJNIEnv();
    if(!env || n>16*1024*1024 || (*env)->PushLocalFrame(env,8)<0) return 0;
    jobject activity=mobile_game_window(env);
    int count=0;
    if(activity){
        jclass cls=(*env)->GetObjectClass(env,activity);
        jmethodID method=(*env)->GetMethodID(env,cls,"publishGameLog","([B)Ljava/lang/String;");
        if(method){
            jbyteArray data=(*env)->NewByteArray(env,(jsize)n);
            if(data){
                (*env)->SetByteArrayRegion(env,data,0,(jsize)n,(const jbyte*)bytes);
                jstring name=(*env)->CallObjectMethod(env,activity,method,data);
                if(!(*env)->ExceptionCheck(env)&&name){
                    const char *s=(*env)->GetStringUTFChars(env,name,NULL);
                    if(s){lua_pushstring(L,s);count=1;(*env)->ReleaseStringUTFChars(env,name,s);}
                }
            }
        }
    }
    if((*env)->ExceptionCheck(env))(*env)->ExceptionClear(env);
    (*env)->PopLocalFrame(env,NULL);
    return count;
}
/* The caller supplies an engine-relative save name. Only Android's private
 * checkpoint helper can choose a sibling, never Lua or an external path. */
int tome_save_checkpoint(const char *path,int operation){
    if(!path||strncmp(path,"/save/",6))return 0;
    /* Pair operations use the canonical, session-scoped virtual slot even
     * on a first save where neither final name exists yet. */
    char *physical=operation<=-2 ? strdup(path) : PHYSFS_getDependentPath(path);
    /* A killed first save may leave a complete .tmp without a final
     * directory entry. Java restricts a virtual path to this session. */
    if (!physical && operation>=0) physical=strdup(path);
    if(!physical)return operation<=-2?-1:0;
    JNIEnv *env=SDL_AndroidGetJNIEnv();
    if(!env||(*env)->PushLocalFrame(env,8)<0){free(physical);return -1;}
    int result=-1;
    jobject activity=mobile_game_window(env);
    if(activity){
        jclass cls=(*env)->GetObjectClass(env,activity);
        jmethodID method=cls?(*env)->GetMethodID(env,cls,"saveCheckpoint","(Ljava/lang/String;I)I"):NULL;
        jstring input=method?(*env)->NewStringUTF(env,physical):NULL;
        if(input)result=(*env)->CallIntMethod(env,activity,method,input,operation);
    }
    free(physical);
    if((*env)->ExceptionCheck(env)){
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
        result=-1;
    }
    (*env)->PopLocalFrame(env,NULL);
    return result;
}
static int restore_checkpoint(lua_State *L){
    const char *path=luaL_checkstring(L,1);
    int seen=luaL_checkint(L,2);
    /* One bit per recovery slot in ReadProtection.py and SaveRecovery. */
    if(seen<0||seen>255)return luaL_error(L,"invalid checkpoint set");
    lua_pushinteger(L,tome_save_checkpoint(path,seen));
    return 1;
}
#ifdef TOME_LUAJIT21
extern int tome_load_plain(lua_State*,const char*,const char*);
#else
extern int __real_luaL_loadfile(lua_State*,const char*);
#endif
int __wrap_luaL_loadfile(lua_State *L,const char *filename){
    const char *p=filename?filename:"";
    while(*p=='/')p++;
    for(size_t i=0;i<sizeof(patches)/sizeof(*patches);i++){
        const Rule *r=&patches[i];
        if(strcmp(p,r->path))continue;
        PHYSFS_File *f=PHYSFS_openRead(filename);
        if(!f)break;
        size_t len=strlen(r->prefix);
        char *buf=malloc(len+r->size);
        int valid=buf && PHYSFS_fileLength(f)==(PHYSFS_sint64)r->size &&
            PHYSFS_read(f,buf+len,1,r->size)==(PHYSFS_sint64)r->size &&
            crc32(0,(Bytef*)buf+len,r->size)==r->crc;
        PHYSFS_close(f);
        if(!valid){
            free(buf);
            if(!strcmp(p,"engine/init.lua") || !strcmp(p,"engine/PlayerProfile.lua") ||
               (mobile_link && (!strncmp(p,"profile-thread/",15) || !strcmp(p,"engine/UserChat.lua") ||
                               !strcmp(p,"mod/dialogs/MainMenu.lua"))))
                return luaL_error(L,"Unsupported online profile source: %s",p);
            printf("[Mobile] skipped mismatched %s\n",p);
            break;
        }
        memcpy(buf,r->prefix,len);
        if(!strcmp(p,"data/general/objects/world-artifacts.lua")){
            buf[len+SOUL_RADIUS_OFFSET]='1';
            memcpy(buf+len+JOLT_OFFSET,JOLT_REMOVAL,sizeof(JOLT_REMOVAL)-1);
            memcpy(buf+len+HYDRA_FOE,HYDRA_FOE_TEXT,sizeof(HYDRA_FOE_TEXT)-1);
            memcpy(buf+len+HYDRA_FIRST,HYDRA_FIRST_TEXT,sizeof(HYDRA_FIRST_TEXT)-1);
            memcpy(buf+len+HYDRA_PAIR,HYDRA_PAIR_TEXT,sizeof(HYDRA_PAIR_TEXT)-1);
            memcpy(buf+len+CELESTIAL_MOON,CELESTIAL_CALL,sizeof(CELESTIAL_CALL)-1);
            memcpy(buf+len+CELESTIAL_STAR,CELESTIAL_CALL,sizeof(CELESTIAL_CALL)-1);
        }
        /* Test the existing count before granting another 10% turn.
           A three-proc limit means that a count above two must stop. */
        if(!strcmp(p,"data/damage_types.lua")) buf[len+ENERGY_LIMIT_OFFSET]='2';
        /* A depleted shield absorbs only its remaining capacity. Keep the
           bypass damage, and preserve Lua source offsets for stack traces. */
        if(!strcmp(p,"mod/class/Actor.lua")){
            memcpy(buf+len+SHIELD_OFFSET,"value         ",sizeof("adjusted_value")-1);
        }
        if(!strcmp(p,"engine/dialogs/ShowErrorStack.lua")){lua_pushcfunction(L,write_error);lua_setglobal(L,"__tomeLog");}
        const char *name=lua_pushfstring(L,"@%s",filename);
        size_t size=len+r->size;
#if defined(MOBILE_SAVE_EDITS) || defined(MOBILE_FOV_EDITS) || defined(MOBILE_PROFILE_POLICY)
		{
            /* Descending byte offsets target the CRC-checked 1.7.6 source.
             * No edits are applied to a custom version from an addon. */
#define APPLY_SAVE_SPAN(at,old,rep) do { \
                size_t pos=len+(at), count=sizeof(rep)-1; \
                if(pos>size || size-pos<(old)){free(buf);return luaL_error(L,"save patch range invalid");} \
                size_t rest=size-pos-(old); \
                if(count>(old)){ \
                    char *more=realloc(buf,pos+count+rest); \
                    if(!more){free(buf);return luaL_error(L,"save patch allocation failed");} \
                    buf=more; \
                } \
                memmove(buf+pos+count,buf+pos+(old),rest); \
                memcpy(buf+pos,rep,count); \
                size=pos+count+rest; \
            } while(0);
            if(!strcmp(p,"mod/class/interface/Combat.lua")){ BUMP_HINT(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"mod/class/uiset/Minimalist.lua")){ BUMP_ICON(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"mod/dialogs/UseItemDialog.lua")){ MOBILE_ITEM(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"mod/dialogs/ShowEquipInven.lua")){ MOBILE_BAG(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"engine/ui/Inventory.lua")){ MOBILE_ROWS(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"mod/class/uiset/Classic.lua")){ BUMP_HELP(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"mod/class/remotedesigner/Main.lua")){ MOBILE_DESIGNER(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"mod/class/Player.lua")){
                GROUND_HOOK(APPLY_SAVE_SPAN)
                SDL_DelEventWatch(mark_finger,NULL);
                SDL_AddEventWatch(mark_finger,NULL);
                lua_pushcfunction(L,ground_touch);
                lua_setglobal(L,"__tomeGroundTouch");
            }
            if(!strcmp(p,"engine/init.lua")){
                MOBILE_PROFILE_POLICY(APPLY_SAVE_SPAN)
                lua_pushboolean(L,mobile_link!=0 && (mobile_network_generation()&1));
                lua_setglobal(L,"__tomeProfileAllowed");
                lua_pushboolean(L,mobile_link!=0);
                lua_setglobal(L,"__tomeProfileSession");
#ifndef TOME_LAB
                extern void mobile_profile_gate(int);
                mobile_profile_gate(mobile_link!=0);
#endif
            }
            if(!strcmp(p,"engine/PlayerProfile.lua") || !strcmp(p,"profile-thread/Client.lua")){
                lua_pushinteger(L,mobile_link);
                lua_setglobal(L,"__tomeLinkMode");
                lua_pushcfunction(L,session_status);
                lua_setglobal(L,"__tomeSessionActive");
            }
            if(!strcmp(p,"mod/dialogs/MainMenu.lua")){
                lua_pushcfunction(L,select_login_field);
                lua_setglobal(L,"__tomeLoginField");
                lua_pushcfunction(L,open_registration);
                lua_setglobal(L,"__tomeRegisterSite");
            }
            MOBILE_PROFILE_EDITS(p,APPLY_SAVE_SPAN)
#ifdef MOBILE_NULLPACK
            MOBILE_NULLPACK(p,APPLY_SAVE_SPAN)
#endif
#ifdef MOBILE_LOCAL_CHOICES
            if(!strcmp(p,"mod/dialogs/MainMenu.lua")){ APPLY_SAVE_SPAN(size-len,0,DEVELOPER_BOOT) }
#endif
            if(!strcmp(p,"mod/dialogs/FirstRun.lua")){
                MOBILE_FIRST_RUN(APPLY_SAVE_SPAN)
                lua_pushcfunction(L,open_official_site);
                lua_setglobal(L,"__tomeOfficialSite");
            }
#ifdef MOBILE_SAVE_EDITS
            if(!strcmp(p,"engine/dialogs/GameMenu.lua")){ MOBILE_MANUAL_SAVE(APPLY_SAVE_SPAN) }
			if(!strcmp(p,"engine/SavefilePipe.lua")){ MOBILE_SAVE_EDITS(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"mod/class/Game.lua")){ MOBILE_SAVE_PAIR(APPLY_SAVE_SPAN) }
#endif
#ifdef MOBILE_READ_GRAPH
            if(!strcmp(p,"engine/class.lua")){ MOBILE_SAVE_ALIASES(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"engine/Module.lua")){lua_pushcfunction(L,restore_checkpoint);lua_setglobal(L,"__tomeReadCheckpoint");}
            if(!strcmp(p,"engine/Savefile.lua")){ MOBILE_READ_GRAPH(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"engine/Module.lua")){ MOBILE_READ_MODULE(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"mod/dialogs/Birther.lua")){ MOBILE_SAVE_NAME(APPLY_SAVE_SPAN) }
            if(!strcmp(p,"engine/ParticlesCallback.lua")){ MOBILE_RESTORE_CALLBACK(APPLY_SAVE_SPAN) }
#endif
#ifdef MOBILE_LOCAL_CHOICES
            if(!strcmp(p,"mod/dialogs/Addons.lua")){
                lua_pushcfunction(L,open_official_mods);
                lua_setglobal(L,"__tomeOfficialMods");
            }
            if(!mobile_link || !strcmp(p,"mod/dialogs/Addons.lua") || !strcmp(p,"engine/Module.lua") ||
               !strcmp(p,"engine/ui/ListColumns.lua")){
                MOBILE_LOCAL_CHOICES(p,APPLY_SAVE_SPAN)
            }
#endif
#ifdef MOBILE_FOV_EDITS
			if(!strcmp(p,"engine/utils.lua")){ MOBILE_FOV_EDITS(APPLY_SAVE_SPAN) }
#endif
#undef APPLY_SAVE_SPAN
        }
#endif
        if(!strcmp(p,"mod/class/interface/Archery.lua")){
            const size_t pos=len+AMMO_SPEED_OFFSET, replacement=sizeof(AMMO_SPEED_EXPR)-1;
            const size_t tail=size-pos-AMMO_SPEED_OLD_SIZE;
            size_t next=pos+replacement+tail;
            if(next>size){
                char *expanded=realloc(buf,next);
                if(!expanded){ free(buf); return luaL_error(L,"archery patch allocation failed"); }
                buf=expanded;
            }
            memmove(buf+pos+replacement,buf+pos+AMMO_SPEED_OLD_SIZE,tail);
            memcpy(buf+pos,AMMO_SPEED_EXPR,replacement);
            size=next;
        }
        if(!strcmp(p,"mod/class/uiset/Minimalist.lua")){
            char *expanded=realloc(buf,size+sizeof(HUD_SUFFIX));
            if(!expanded){ free(buf); return luaL_error(L,"HUD allocation failed"); }
            buf=expanded;
            memcpy(buf+size,HUD_SUFFIX,sizeof(HUD_SUFFIX)-1);
            size+=sizeof(HUD_SUFFIX)-1;
        }
        if(!strcmp(p,"mod/class/Game.lua")){
            char *expanded=realloc(buf,size+sizeof(GAME_SUFFIX));
            if(!expanded){ free(buf); return luaL_error(L,"sweep allocation failed"); }
            buf=expanded;
            memcpy(buf+size,GAME_SUFFIX,sizeof(GAME_SUFFIX)-1);
            size+=sizeof(GAME_SUFFIX)-1;
#ifdef TOME_LAB
            if(!lab_append(&buf,&size)){
                free(buf);
                return luaL_error(L,"missing or unsafe private lab script");
            }
#endif
        }
        int rc=luaL_loadbuffer(L,buf,size,name);
        lua_remove(L,-2);
        free(buf);
        printf("[Mobile] %s %s\n",rc?"invalid":"loaded",p);
        return rc;
    }
#ifdef TOME_LUAJIT21
    int status=tome_load_plain(L,filename,NULL);
    if(status && (!strncmp(p,"loader/",7) || !strncmp(p,"bootstrap/",10)))
        fprintf(stderr,"[Mobile] %s load failed: %s\n",p,lua_tostring(L,-1));
    return status;
#else
    return __real_luaL_loadfile(L,filename);
#endif
}
