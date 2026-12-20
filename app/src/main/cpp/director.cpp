#include <jni.h>
#include <speech.h>
#include <vector>
#include <atomic>

// Neural.queue owns the model and serializes load, synthesis and disposal.
static speech_model *model;
static std::atomic<int> epoch{0};
struct Audio {
    int ticket;
    std::vector<float> samples;
};
static int collect(const float *p, size_t n, void *data) {
    Audio &a=*static_cast<Audio*>(data);
    if(epoch.load()!=a.ticket || a.samples.size()+n>24000*75) return 1;
    a.samples.insert(a.samples.end(),p,p+n);
    return 0;
}
extern "C" JNIEXPORT void JNICALL Java_app_folio_Studio_release(JNIEnv*,jclass) {
    if(model) speech_model_free(model);
    model=nullptr;
}
extern "C" JNIEXPORT void JNICALL Java_app_folio_Studio_cancel(JNIEnv*,jclass) {
    ++epoch;
}
extern "C" JNIEXPORT jfloatArray JNICALL Java_app_folio_Studio_render(
        JNIEnv *env,jclass,jstring path,jstring text,jstring voice,jstring style,jstring language,jint seed) {
    Audio audio{epoch.load(),{}};
    if(!model) {
        speech_load_params *params=nullptr;
        if(speech_load_params_new(&params)!=SPEECH_OK) return nullptr;
        speech_load_params_set_threads(params,3);
        const char *file=env->GetStringUTFChars(path,nullptr);
        auto status=speech_model_load(file,params,&model);
        env->ReleaseStringUTFChars(path,file);
        speech_load_params_free(params);
        if(status!=SPEECH_OK) return nullptr;
    }
    speech_request *r=nullptr;
    if(speech_request_new(model,&r)!=SPEECH_OK) return nullptr;
    const char *words=env->GetStringUTFChars(text,nullptr);
    const char *speaker=env->GetStringUTFChars(voice,nullptr);
    const char *instructions=env->GetStringUTFChars(style,nullptr);
    const char *lang=env->GetStringUTFChars(language,nullptr);
    bool ok=speech_request_set_text(r,words)==SPEECH_OK &&
        speech_request_set_string(r,SPEECH_OPT_LANGUAGE,lang)==SPEECH_OK &&
        speech_request_set_string(r,SPEECH_OPT_VOICE,speaker)==SPEECH_OK &&
        speech_request_set_string(r,SPEECH_OPT_INSTRUCTIONS,instructions)==SPEECH_OK &&
        speech_request_set_int(r,SPEECH_OPT_SEED,seed)==SPEECH_OK &&
        audio.ticket==epoch.load() && speech_synthesize(r,collect,&audio)==SPEECH_OK;
    speech_request_free(r);
    env->ReleaseStringUTFChars(text,words);
    env->ReleaseStringUTFChars(voice,speaker);
    env->ReleaseStringUTFChars(style,instructions);
    env->ReleaseStringUTFChars(language,lang);
    if(!ok || audio.samples.empty()) return nullptr;
    auto result=env->NewFloatArray(audio.samples.size());
    if(result) env->SetFloatArrayRegion(result,0,audio.samples.size(),audio.samples.data());
    return result;
}
