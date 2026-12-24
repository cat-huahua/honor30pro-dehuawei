typedef unsigned long U;
static long sys(long n,long a,long b,long c,long d,long e,long f){register long x0 __asm__("x0")=a,x1 __asm__("x1")=b,x2 __asm__("x2")=c,x3 __asm__("x3")=d,x4 __asm__("x4")=e,x5 __asm__("x5")=f,x8 __asm__("x8")=n;__asm__ volatile("svc #0":"+r"(x0):"r"(x1),"r"(x2),"r"(x3),"r"(x4),"r"(x5),"r"(x8):"memory");return x0;}
static void S(const char*s){long n=0;while(s[n])n++;sys(64,2,(long)s,n,0,0,0);}
static void N(long v){char b[32];int i=31;b[i--]=0;int neg=v<0;if(neg)v=-v;if(!v)b[i--]='0';while(v){b[i--]='0'+v%10;v/=10;}if(neg)b[i--]='-';S(&b[i+1]);}
static void E(const char*name,long r){if(r<0){S(name);S(" rc=");N(r);S("\n");}}
#define ROOT "/data/local/tmp/redroid/root"
#define MS_REC 16384
#define MS_PRIVATE (1<<18)
#define MNT_DETACH 2
void _start(void){
    long r;
    r=sys(40,(long)"none",(long)"/",0,MS_PRIVATE|MS_REC,0,0); E("make-private",r);
    mkdir:;
    sys(34,-100,(long)ROOT "/.oldroot",0755,0,0,0);
    r=sys(49,(long)ROOT,0,0,0,0,0); E("chdir",r);
    r=sys(41,(long)".",(long)".oldroot",0,0,0,0); E("pivot_root",r);
    if(r<0){S("fail pivot\n");sys(93,3,0,0,0,0,0);}
    sys(39,(long)"/.oldroot",MNT_DETACH,0,0,0,0);
    /* never let guest init reboot the phone on fatal errors */
    sys(167,24,22,0,0,0,0); /* prctl(PR_CAPBSET_DROP, CAP_SYS_BOOT) */
    {
        struct sock_filter { unsigned short code; unsigned char jt, jf; unsigned int k; };
        struct sock_fprog { unsigned short len; struct sock_filter *filter; };
        static struct sock_filter filt[] = {
            {0x20,0,0,0},            /* LD W ABS 0 (seccomp_data.nr) */
            {0x15,0,1,142},          /* JEQ __NR_reboot(142) */
            {0x06,0,0,0x00050001},   /* RET ERRNO|EPERM */
            {0x06,0,0,0x7fff0000}    /* RET ALLOW */
        };
        static struct sock_fprog prog = {4, filt};
        sys(167,38,1,0,0,0,0);       /* PR_SET_NO_NEW_PRIVS */
        long src=sys(167,22,2,(long)&prog,0,0,0); /* PR_SET_SECCOMP FILTER */
        if(src<0){S("pivot: seccomp failed\n");}
    }
    char *argv[]={"/init","qemu=1","androidboot.hardware=redroid",0};
    char *envp[]={"ANDROID_ROOT=/system","ANDROID_DATA=/data","ANDROID_RUNTIME_ROOT=/system","ANDROID_TZDATA_ROOT=/system","EXTERNAL_STORAGE=/sdcard","PATH=/system/bin:/system/xbin:/vendor/bin",0};
    sys(221,(long)"/init",(long)argv,(long)envp,0,0,0);
    S("pivot: exec /init failed\n");
    sys(93,4,0,0,0,0,0);
}
