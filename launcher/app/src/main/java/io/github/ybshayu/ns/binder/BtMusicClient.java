package io.github.ybshayu.ns.binder;

import io.github.ybshayu.ns.HsaeService;

import android.graphics.Bitmap;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

/**
 * Hand-rolled client for com.hsae.auto.IBINDER_BT_MUSIC_MANAGER.
 *
 * Wire protocol of the HSAE autosdk service:
 *   Interface:  com.hsae.autosdk.bt.music.IBTMusicManager
 *     transact(1)  isConnected() -> int
 *     transact(13) getTrackName() -> String
 *     transact(14) getAlbumName() -> String
 *     transact(15) getArtistName() -> String
 *     transact(20) getBtMusicInfo() -> BTMusicInfo (name, artist, album, bitmap)
 *     transact(24) registerBTMusicListener(listener)   (one-way)
 *     transact(25) unregisterBTMusicListener(listener) (one-way)
 *
 * Callback com.hsae.autosdk.bt.music.IBTMusicListener delivers:
 *   code 1: onModeChanged(int shuffle, int repeat)
 *   code 2: onPlaybackStateChanged(int state)
 *   code 3: onTrackProgress(long position, long duration)
 *   code 4: syncBtMusicInfo(BTMusicInfo)  {String name, artist, album; Bitmap}
 *   code 5: syncAudioWarningInfo(int)
 *   code 6: syncBtMusicProtocolState(int)
 *
 * NOTE: BTMusicInfo has NO lyrics field. Whether lyrics ride on the
 * A2DP_METADATA broadcast is exactly what the probe must discover.
 */
public final class BtMusicClient {

    private static final String TAG = "BtMusicClient";
    private static final String DESCRIPTOR = "com.hsae.autosdk.bt.music.IBTMusicManager";
    private static final String CB_DESCRIPTOR = "com.hsae.autosdk.bt.music.IBTMusicListener";

    private static final int T_IS_CONNECTED = 1;
    private static final int T_PAUSE = 2;
    private static final int T_PLAY = 3;
    private static final int T_PREV = 4;
    private static final int T_NEXT = 5;
    private static final int T_GET_TRACK_NAME = 13;
    private static final int T_GET_ALBUM_NAME = 14;
    private static final int T_GET_ARTIST_NAME = 15;
    private static final int T_GET_BT_MUSIC_INFO = 20;
    private static final int T_REGISTER = 24;
    private static final int T_UNREGISTER = 25;

    public interface Listener {
        void onEvent(String what, String detail);
    }

    private final IBinder remote;
    private final Listener listener;
    private final CallbackStub stub = new CallbackStub();
    private boolean registered = false;

    private BtMusicClient(IBinder remote, Listener listener) {
        this.remote = remote;
        this.listener = listener;
    }

    public static BtMusicClient connect(Listener listener) {
        IBinder b = HsaeService.get(HsaeService.BT_MUSIC_MANAGER);
        if (b == null) return null;
        return new BtMusicClient(b, listener);
    }

    public boolean register() {
        if (remote == null) return false;
        Parcel data = Parcel.obtain();
        boolean ok = false;
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeStrongBinder(stub);
            remote.transact(T_REGISTER, data, null, 0);
            registered = true;
            ok = true;
            Log.i(TAG, "registerBTMusicListener -> ok");
        } catch (Throwable t) {
            Log.w(TAG, "register failed: " + t);
        } finally {
            data.recycle();
        }
        return ok;
    }

    public void unregister() {
        if (remote == null || !registered) return;
        Parcel data = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeStrongBinder(stub);
            remote.transact(T_UNREGISTER, data, null, 0);
            registered = false;
        } catch (Throwable t) {
            Log.w(TAG, "unregister failed: " + t);
        } finally {
            data.recycle();
        }
    }

    // ---- polling getters (safe, no side effects) ----

    public boolean isConnected() {
        return callBool(T_IS_CONNECTED, false);
    }

    // ---- playback control (transact codes recovered from autosdk 0913) ----

    public void play() {
        callVoid(T_PLAY);
    }

    public void pause() {
        callVoid(T_PAUSE);
    }

    public void prev() {
        callVoid(T_PREV);
    }

    public void next() {
        callVoid(T_NEXT);
    }

    private void callVoid(int code) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            remote.transact(code, data, reply, 0);
            reply.readException();
        } catch (Throwable t) {
            Log.w(TAG, "transact(" + code + ") failed: " + t);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    public String getTrackName() {
        return callString(T_GET_TRACK_NAME);
    }

    public String getArtistName() {
        return callString(T_GET_ARTIST_NAME);
    }

    public String getAlbumName() {
        return callString(T_GET_ALBUM_NAME);
    }

    /** Poll the full info parcel; bitmap is only reported by dimensions. */
    public String getBtMusicInfoSummary() {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            remote.transact(T_GET_BT_MUSIC_INFO, data, reply, 0);
            reply.readException();
            if (reply.readInt() == 0) return "null";
            String name = reply.readString();
            String artist = reply.readString();
            String album = reply.readString();
            Bitmap bm = (Bitmap) reply.readParcelable(Bitmap.class.getClassLoader());
            String art = bm != null ? (bm.getWidth() + "x" + bm.getHeight()) : "none";
            return "name=" + name + " artist=" + artist + " album=" + album + " artwork=" + art;
        } catch (Throwable t) {
            return "<error: " + t + ">";
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private boolean callBool(int code, boolean def) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            remote.transact(code, data, reply, 0);
            reply.readException();
            return reply.readInt() != 0;
        } catch (Throwable t) {
            return def;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private String callString(int code) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            remote.transact(code, data, reply, 0);
            reply.readException();
            return reply.readString();
        } catch (Throwable t) {
            return "<error: " + t + ">";
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private final class CallbackStub extends Binder {
        CallbackStub() {
            attachInterface(null, CB_DESCRIPTOR);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            try {
                data.enforceInterface(CB_DESCRIPTOR);
            } catch (Throwable ignored) {
            }
            try {
                switch (code) {
                    case 1: {
                        int shuffle = data.readInt();
                        int repeat = data.readInt();
                        emit("onModeChanged", "shuffle=" + shuffle + " repeat=" + repeat);
                        return true;
                    }
                    case 2: {
                        int state = data.readInt();
                        emit("onPlaybackStateChanged", "state=" + state);
                        return true;
                    }
                    case 3: {
                        long pos = data.readLong();
                        long dur = data.readLong();
                        emit("onTrackProgress", "pos=" + pos + "ms dur=" + dur + "ms");
                        return true;
                    }
                    case 4: {
                        if (data.readInt() != 0) {
                            String name = data.readString();
                            String artist = data.readString();
                            String album = data.readString();
                            Bitmap bm = (Bitmap) data.readParcelable(Bitmap.class.getClassLoader());
                            String art = bm != null ? (bm.getWidth() + "x" + bm.getHeight()) : "none";
                            emit("syncBtMusicInfo", "name=" + name + " artist=" + artist
                                    + " album=" + album + " artwork=" + art);
                        } else {
                            emit("syncBtMusicInfo", "null");
                        }
                        return true;
                    }
                    case 5: {
                        int info = data.readInt();
                        emit("syncAudioWarningInfo", "info=" + info);
                        return true;
                    }
                    case 6: {
                        int state = data.readInt();
                        emit("syncBtMusicProtocolState", "state=" + state);
                        return true;
                    }
                    default:
                        return super.onTransact(code, data, reply, flags);
                }
            } catch (Throwable t) {
                Log.w(TAG, "callback error code=" + code + " " + t);
                return true;
            }
        }

        private void emit(String what, String detail) {
            if (listener != null) listener.onEvent(what, detail);
        }
    }
}
