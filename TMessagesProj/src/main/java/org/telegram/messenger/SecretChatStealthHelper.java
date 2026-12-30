package org.telegram.messenger;

import android.os.SystemClock;

import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;

public class SecretChatStealthHelper {

    private static volatile boolean unlocked = false;
    private static int tapCount = 0;
    private static long lastTapTime = 0L;

    // Maksimal jeda antar ketukan (500 ms) agar dihitung sebagai klik 3x
    private static final long TRIPLE_TAP_WINDOW_MS = 500L;
    private static final int REQUIRED_TAPS = 3;

    public static boolean isUnlocked() {
        return unlocked;
    }

    public static void unlock() {
        unlocked = true;
    }

    public static void lock() {
        unlocked = false;
        tapCount = 0;
        lastTapTime = 0L;
    }

    /**
     * Panggil setiap kali header "Telegram" diketuk.
     * Return true tepat pada ketukan ke-3 dalam rentang waktu yang ditentukan.
     */
    public static boolean registerHeaderTap() {
        long now = SystemClock.elapsedRealtime(); // aman dari perubahan jam HP
        if (now - lastTapTime > TRIPLE_TAP_WINDOW_MS) {
            tapCount = 1;
        } else {
            tapCount++;
        }
        lastTapTime = now;

        if (tapCount >= REQUIRED_TAPS) {
            tapCount = 0;
            lastTapTime = 0L;
            unlocked = true;
            return true;
        }
        return false;
    }

    /**
     * Mengembalikan salinan daftar dialog TANPA Secret Chat sama sekali.
     * Penting: jangan pernah memanggil source.remove() langsung karena itu akan
     * menghapus dialog dari memori MessagesController!
     */
    public static ArrayList<TLRPC.Dialog> filterOutSecretDialogs(ArrayList<TLRPC.Dialog> source) {
        if (source == null || source.isEmpty()) {
            return source;
        }

        boolean hasSecret = false;
        for (int i = 0; i < source.size(); i++) {
            TLRPC.Dialog d = source.get(i);
            if (d != null && DialogObject.isEncryptedDialog(d.id)) {
                hasSecret = true;
                break;
            }
        }
        if (!hasSecret) {
            return source;
        }

        ArrayList<TLRPC.Dialog> filtered = new ArrayList<>(source.size());
        for (int i = 0; i < source.size(); i++) {
            TLRPC.Dialog d = source.get(i);
            if (d != null && !DialogObject.isEncryptedDialog(d.id)) {
                filtered.add(d);
            }
        }
        return filtered;
    }

    /**
     * Mengambil semua Secret Chat dari Main (folder 0) dan Archive (folder 1),
     * diurutkan dari pesan terbaru.
     */
    public static ArrayList<TLRPC.Dialog> getSecretDialogs(int currentAccount) {
        ArrayList<TLRPC.Dialog> secrets = new ArrayList<>();
        HashSet<Long> seen = new HashSet<>();
        MessagesController mc = MessagesController.getInstance(currentAccount);

        int[] folders = new int[]{0, 1};
        for (int folder : folders) {
            ArrayList<TLRPC.Dialog> list = mc.getDialogs(folder);
            if (list == null) {
                continue;
            }
            for (int i = 0; i < list.size(); i++) {
                TLRPC.Dialog d = list.get(i);
                if (d != null && DialogObject.isEncryptedDialog(d.id) && seen.add(d.id)) {
                    secrets.add(d);
                }
            }
        }

        Collections.sort(secrets, (a, b) -> Integer.compare(b.last_message_date, a.last_message_date));
        return secrets;
    }

    /**
     * Mengambil enc_id dari Secret Chat paling baru. Return 0 jika belum ada.
     */
    public static int getLatestSecretChatId(int currentAccount) {
        ArrayList<TLRPC.Dialog> secrets = getSecretDialogs(currentAccount);
        if (secrets.isEmpty()) {
            return 0;
        }
        return DialogObject.getEncryptedChatId(secrets.get(0).id);
    }
}
