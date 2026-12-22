package com.fireframe.home;

// How far an update of FireFrame is, so that only one runs at a time. Plain Java, so test.sh covers it.
class UpdateStep {
    static final int IDLE = 0, DOWNLOADING = 1, CONFIRM = 2;

    int now = IDLE, session = -1; // the install session that waits for the OK, -1 before that

    // False if an update is already under way.
    boolean start() {
        if (now != IDLE) return false;
        now = DOWNLOADING;
        return true;
    }

    // Downloaded: from here on, Android's installer answers.
    void committed(int id) {
        now = CONFIRM;
        session = id;
    }

    // The installer wants the OK for session id. False if another update is under way. The one of a FireFrame
    // that was closed in the meantime is taken over.
    boolean asked(int id) {
        if (now == IDLE) committed(id);
        return session == id;
    }

    // Over: failed, cancelled or installed. id is -1 if the download failed. False for the answer to an older session.
    boolean ended(int id) {
        if (now == IDLE || session != id) return false;
        now = IDLE;
        session = -1;
        return true;
    }
}
