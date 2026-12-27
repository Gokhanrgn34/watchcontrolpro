package com.gokhan.watchcontrol.shared;

/** Telefon ile saat arasındaki mesaj yolları. */
public final class Protocol {
    private Protocol() {}
    public static final String CAP_PHONE = "wcp_phone";
    public static final String CAP_WATCH = "wcp_watch";

    // Saat -> telefon (komut)
    public static final String CMD = "/cmd/";
    public static final String PING = "ping";
    public static final String STATUS = "status";
    public static final String FIND = "find";
    public static final String STOP = "stop";
    public static final String TORCH = "torch";
    public static final String PHOTO_BACK = "photo_back";
    public static final String PHOTO_FRONT = "photo_front";
    public static final String VIDEO = "video";
    public static final String AUDIO = "audio";
    public static final String LIVE_START = "live_start";
    public static final String LIVE_STOP = "live_stop";
    public static final String SOS = "sos";
    public static final String IR = "ir";
    public static final String VOICE = "voice";
    public static final String HEALTH = "health";
    public static final String NETTEST = "nettest";

    // Telefon -> saat (komut): saat mikrofonunu/konumunu telefona akıt
    public static final String PCMD = "/pcmd/";
    public static final String LISTEN_START = "listen_start";
    public static final String LISTEN_STOP = "listen_stop";
    public static final String LOC_START = "loc_start";
    public static final String LOC_STOP = "loc_stop";

    // Telefon -> saat (bilgi)
    public static final String REPLY = "/reply";
    public static final String THUMB = "/thumb";
    public static final String THEME = "/theme";
    public static final String LIVE_CHANNEL = "/live";

    // Saat -> telefon (bilgi / canlı akış)
    public static final String LOC = "/loc";
    public static final String LIVE_FROM_WATCH = "/livewatch";

    public static final int SAMPLE_RATE = 16000;
}
