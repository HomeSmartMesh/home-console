#include <jni.h>
#include <stdlib.h>

extern char *homeStart(char *settings, char *address, char *target);
extern int homeMove(char *settings);
extern int homeFailing(void);
extern void homeStop(void);

#define NATIVE(type, name) JNIEXPORT type JNICALL Java_io_github_homesmartmesh_homeconsole_TunnelNative_##name

NATIVE(jstring, start)(JNIEnv *env, jobject self, jstring settings, jstring address, jstring target) {
	const char *s = (*env)->GetStringUTFChars(env, settings, 0);
	const char *a = (*env)->GetStringUTFChars(env, address, 0);
	const char *t = (*env)->GetStringUTFChars(env, target, 0);
	char *result = homeStart((char *)s, (char *)a, (char *)t);
	(*env)->ReleaseStringUTFChars(env, settings, s);
	(*env)->ReleaseStringUTFChars(env, address, a);
	(*env)->ReleaseStringUTFChars(env, target, t);
	jstring answer = (*env)->NewStringUTF(env, result);
	free(result);
	return answer;
}

NATIVE(jboolean, move)(JNIEnv *env, jobject self, jstring settings) {
	const char *s = (*env)->GetStringUTFChars(env, settings, 0);
	int done = homeMove((char *)s);
	(*env)->ReleaseStringUTFChars(env, settings, s);
	return done ? JNI_TRUE : JNI_FALSE;
}

NATIVE(jboolean, failing)(JNIEnv *env, jobject self) {
	return homeFailing() ? JNI_TRUE : JNI_FALSE;
}

NATIVE(void, stop)(JNIEnv *env, jobject self) {
	homeStop();
}
