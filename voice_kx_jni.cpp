#include <jni.h>
#include <sodium.h>
#include <cstring>

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_wifivoice_NativeKeyExchange_nativeGenerateKeypair(
        JNIEnv *env,
        jobject /* thiz */) {
    if (sodium_init() < 0) {
        return nullptr;
    }
    uint8_t pk[crypto_kx_PUBLICKEYBYTES];
    uint8_t sk[crypto_kx_SECRETKEYBYTES];
    crypto_kx_keypair(pk, sk);

    /* Devuelve [0..31] = publicKey, [32..63] = secretKey */
    jbyteArray out = env->NewByteArray(crypto_kx_PUBLICKEYBYTES + crypto_kx_SECRETKEYBYTES);
    if (out) {
        env->SetByteArrayRegion(out, 0, crypto_kx_PUBLICKEYBYTES,
                                reinterpret_cast<const jbyte *>(pk));
        env->SetByteArrayRegion(out, crypto_kx_PUBLICKEYBYTES, crypto_kx_SECRETKEYBYTES,
                                reinterpret_cast<const jbyte *>(sk));
    }
    sodium_memzero(sk, sizeof(sk));
    return out;
}

/* Devuelve 64 bytes: [0..31] = txKey, [32..63] = rxKey */
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_wifivoice_NativeKeyExchange_nativeDeriveSessionKeys(
        JNIEnv *env,
        jobject /* thiz */,
        jboolean isCaller,
        jbyteArray myPkArr,
        jbyteArray mySkArr,
        jbyteArray peerPkArr) {
    if (sodium_init() < 0 || !myPkArr || !mySkArr || !peerPkArr) {
        return nullptr;
    }
    if (env->GetArrayLength(myPkArr) != crypto_kx_PUBLICKEYBYTES ||
        env->GetArrayLength(mySkArr) != crypto_kx_SECRETKEYBYTES ||
        env->GetArrayLength(peerPkArr) != crypto_kx_PUBLICKEYBYTES) {
        return nullptr;
    }

    uint8_t myPk[crypto_kx_PUBLICKEYBYTES];
    uint8_t mySk[crypto_kx_SECRETKEYBYTES];
    uint8_t peerPk[crypto_kx_PUBLICKEYBYTES];
    uint8_t rxKey[crypto_kx_SESSIONKEYBYTES];
    uint8_t txKey[crypto_kx_SESSIONKEYBYTES];

    env->GetByteArrayRegion(myPkArr, 0, sizeof(myPk), reinterpret_cast<jbyte *>(myPk));
    env->GetByteArrayRegion(mySkArr, 0, sizeof(mySk), reinterpret_cast<jbyte *>(mySk));
    env->GetByteArrayRegion(peerPkArr, 0, sizeof(peerPk), reinterpret_cast<jbyte *>(peerPk));

    int rc = isCaller
        ? crypto_kx_client_session_keys(rxKey, txKey, myPk, mySk, peerPk)
        : crypto_kx_server_session_keys(rxKey, txKey, myPk, mySk, peerPk);

    sodium_memzero(mySk, sizeof(mySk));
    if (rc != 0) {
        /* Clave pública remota inválida (punto de orden bajo, etc.) */
        sodium_memzero(rxKey, sizeof(rxKey));
        sodium_memzero(txKey, sizeof(txKey));
        return nullptr;
    }

    jbyteArray out = env->NewByteArray(crypto_kx_SESSIONKEYBYTES * 2);
    if (out) {
        env->SetByteArrayRegion(out, 0, crypto_kx_SESSIONKEYBYTES,
                                reinterpret_cast<const jbyte *>(txKey));
        env->SetByteArrayRegion(out, crypto_kx_SESSIONKEYBYTES, crypto_kx_SESSIONKEYBYTES,
                                reinterpret_cast<const jbyte *>(rxKey));
    }
    sodium_memzero(rxKey, sizeof(rxKey));
    sodium_memzero(txKey, sizeof(txKey));
    return out;
}
