typedef struct {
    int                fd;
    struct sockaddr_in peer;
    uint8_t            tx_key[KEY_LEN];
    uint8_t            rx_key[KEY_LEN];
    uint32_t           tx_seq;
    uint32_t           highest_rx_seq;
    bool               has_rx;
    JitterBuffer       jb;
} VoiceTransport;

int vt_init(VoiceTransport *vt, uint16_t local_port,
            const char *peer_ip, uint16_t peer_port,
            const uint8_t tx_key[KEY_LEN],
            const uint8_t rx_key[KEY_LEN]) {
    if (sodium_init() < 0) {
        return -1;
    }
    memset(vt, 0, sizeof(*vt));
    memcpy(vt->tx_key, tx_key, KEY_LEN);
    memcpy(vt->rx_key, rx_key, KEY_LEN);
    jb_init(&vt->jb);
    /* ... resto de socket(), IP_TOS, bind() e inet_pton() igual ... */
    return 0;
}
/* En vt_send_opus: */
crypto_aead_xchacha20poly1305_ietf_encrypt(
    ct, &out_len, opus, opus_len,
    (const uint8_t *)&hdr, sizeof(hdr),
    NULL, nonce, vt->tx_key);

/* En vt_recv_once: */
if (crypto_aead_xchacha20poly1305_ietf_decrypt(
        plain, &plain_len, NULL,
        ct, ct_len,
        (const uint8_t *)&hdr, sizeof(hdr),
        nonce, vt->rx_key) != 0) {
    return -1;
}

/* En vt_close: */
sodium_memzero(vt->tx_key, sizeof(vt->tx_key));
sodium_memzero(vt->rx_key, sizeof(vt->rx_key));
