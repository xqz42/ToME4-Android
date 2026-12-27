/* Single request mailbox. Only the GL thread calls Lua. */
static SDL_SpinLock sheet_lock;
static int sheet_seq,sheet_op,sheet_row,sheet_len;
static char sheet_data[262144];
JNIEXPORT jint JNICALL Java_org_tome_mobilelab_Game_sheetRequest(JNIEnv *e,jclass c,jint op,jint row){
 SDL_AtomicLock(&sheet_lock);
 sheet_seq=sheet_seq>=1000000000?1:sheet_seq+1;
 int id=sheet_seq;sheet_op=op;sheet_row=row;sheet_len=-1;
 SDL_AtomicUnlock(&sheet_lock);return id;
}
JNIEXPORT jbyteArray JNICALL Java_org_tome_mobilelab_Game_sheetRead(JNIEnv *e,jclass c,jint id){
 SDL_AtomicLock(&sheet_lock);
 int n=id==sheet_seq?sheet_len:-1;
 SDL_AtomicUnlock(&sheet_lock);
 if(n<0)return NULL;
 jbyteArray arr=(*e)->NewByteArray(e,n);
 if(!arr)return NULL;
 SDL_AtomicLock(&sheet_lock);
 if(id==sheet_seq && n==sheet_len)(*e)->SetByteArrayRegion(e,arr,0,n,(jbyte*)sheet_data);
 else arr=NULL;
 SDL_AtomicUnlock(&sheet_lock);return arr;
}
static int sheet_poll(lua_State *L){
 if(lua_gettop(L)){
  int id=luaL_checkint(L,1);size_t n;const char *s=luaL_checklstring(L,2,&n);
  SDL_AtomicLock(&sheet_lock);
  if(id==sheet_seq){sheet_len=n>sizeof(sheet_data)?0:(int)n;memcpy(sheet_data,s,sheet_len);}
  SDL_AtomicUnlock(&sheet_lock);return 0;
 }
 SDL_AtomicLock(&sheet_lock);
 int op=sheet_op,id=sheet_seq,row=sheet_row;sheet_op=0;
 SDL_AtomicUnlock(&sheet_lock);
 if(!op)return 0;
 lua_pushinteger(L,id);lua_pushinteger(L,op);lua_pushinteger(L,row);return 3;
}
