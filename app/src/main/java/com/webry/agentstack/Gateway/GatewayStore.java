package com.webry.agentstack.Gateway;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * What this phone remembers: who it is connected to, which texts it already handled, and reports the server
 * does not have yet. The words of a text and full phone numbers are never kept.
 */
public final class GatewayStore extends SQLiteOpenHelper {

    private static GatewayStore only;
    private final SharedPreferences about;

    private GatewayStore(Context context) {
        super(context, "gateway.db", null, 1);
        about = context.getSharedPreferences("Gateway", Context.MODE_PRIVATE);
    }

    public static synchronized GatewayStore of(Context context) {
        if (only == null) {
            only = new GatewayStore(context.getApplicationContext());
        }
        return only;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE jobs (id TEXT PRIMARY KEY, number TEXT NOT NULL, parts INTEGER NOT NULL DEFAULT 1, step TEXT NOT NULL, reason TEXT, at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE parts (job TEXT NOT NULL, part INTEGER NOT NULL, kind TEXT NOT NULL, result TEXT NOT NULL, PRIMARY KEY (job, part, kind))");
        db.execSQL("CREATE TABLE reports (id INTEGER PRIMARY KEY AUTOINCREMENT, job TEXT NOT NULL, step TEXT NOT NULL, reason TEXT, at INTEGER NOT NULL, told INTEGER NOT NULL DEFAULT 0, UNIQUE (job, step))");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
    }

    // Who this phone is.

    public boolean connected() {
        return !id().isEmpty();
    }

    public String id() {
        return about.getString("id", "");
    }

    public String serverKey() {
        return about.getString("server_key", "");
    }

    public String account() {
        return about.getString("account", "");
    }

    /** The characters to compare with the panel. */
    public String match() {
        return about.getString("match", "");
    }

    /** waiting, confirmed or active, as the server last said. */
    public String state() {
        return about.getString("state", "waiting");
    }

    /** When the server last answered, in milliseconds, or 0. */
    public long seen() {
        return about.getLong("seen", 0);
    }

    void connect(String id, String serverKey, String account, String match, String state) {
        forget();
        about.edit().putString("id", id).putString("server_key", serverKey).putString("account", account)
                .putString("match", match).putString("state", state).putLong("seen", System.currentTimeMillis()).commit();
    }

    void seen(String state) {
        about.edit().putString("state", state).putLong("seen", System.currentTimeMillis()).apply();
    }

    /** Seconds the server's clock is ahead of this phone's. */
    long clock() {
        return about.getLong("clock", 0);
    }

    void clock(long seconds) {
        about.edit().putLong("clock", seconds).apply();
    }

    /** Removes the connection and its list. */
    synchronized void forget() {
        about.edit().remove("id").remove("server_key").remove("account").remove("match").remove("state").remove("seen").commit();
        SQLiteDatabase db = getWritableDatabase();
        db.delete("jobs", null, null);
        db.delete("parts", null, null);
        db.delete("reports", null, null);
    }

    // Texts.

    /** Writes down that this phone has a text, before sending it. False when it already had it: then it must not be sent again. */
    synchronized boolean begin(String job, String number, int parts) {
        SQLiteDatabase db = getWritableDatabase();
        long old = System.currentTimeMillis() - 7L * 24 * 3600 * 1000;
        db.delete("reports", "at < " + old, null);
        db.delete("parts", "job IN (SELECT id FROM jobs WHERE at < " + old + ")", null);
        db.delete("jobs", "at < " + old, null);
        ContentValues row = new ContentValues();
        row.put("id", job);
        row.put("number", Protocol.hidden(number));
        row.put("parts", parts);
        row.put("step", "handed");
        row.put("at", System.currentTimeMillis());
        return db.insertWithOnConflict("jobs", null, row, SQLiteDatabase.CONFLICT_IGNORE) != -1;
    }

    /** Keeps one step for the server. The first word on each step stands. */
    synchronized void step(String job, String step, String reason) {
        ContentValues report = new ContentValues();
        report.put("job", job);
        report.put("step", step);
        report.put("reason", reason);
        report.put("at", System.currentTimeMillis());
        SQLiteDatabase db = getWritableDatabase();
        if (db.insertWithOnConflict("reports", null, report, SQLiteDatabase.CONFLICT_IGNORE) != -1) {
            ContentValues row = new ContentValues();
            row.put("step", step);
            row.put("reason", reason);
            db.update("jobs", row, "id = ?", new String[]{job});
        }
    }

    /**
     * A long text goes out in parts, and Android answers for each one. Only when all have answered is the text sent,
     * and one failed part makes it failed.
     */
    synchronized void part(String job, int part, String kind, String result) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues row = new ContentValues();
        row.put("job", job);
        row.put("part", part);
        row.put("kind", kind);
        row.put("result", result);
        if (db.insertWithOnConflict("parts", null, row, SQLiteDatabase.CONFLICT_IGNORE) == -1) {
            return;
        }
        try (Cursor c = db.rawQuery("SELECT (SELECT parts FROM jobs WHERE id = ?1), COUNT(*), MAX(CASE WHEN result = 'ok' THEN '' ELSE result END) FROM parts WHERE job = ?1 AND kind = ?2",
                new String[]{job, kind})) {
            if (!c.moveToFirst() || c.isNull(0) || c.getInt(1) < c.getInt(0)) {
                return;
            }
            String problem = c.getString(2);
            if (kind.equals("delivered")) {
                if (problem.isEmpty()) {
                    step(job, "delivered", null);
                }
            } else {
                step(job, problem.isEmpty() ? "sent" : "failed", problem.isEmpty() ? null : problem);
            }
        }
    }

    static final class Report {
        long id;
        String job, step, reason;
    }

    /** The oldest reports the server does not have yet. */
    synchronized List<Report> reports() {
        List<Report> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT r.id, r.job, r.step, r.reason FROM reports r WHERE r.told = 0 ORDER BY r.id LIMIT 100", null)) {
            while (c.moveToNext()) {
                Report r = new Report();
                r.id = c.getLong(0);
                r.job = c.getString(1);
                r.step = c.getString(2);
                r.reason = c.getString(3);
                out.add(r);
            }
        }
        return out;
    }

    public synchronized int unreported() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM reports WHERE told = 0", null)) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }

    /** The server has it. The row stays, marked, so the same step is never reported as something new. */
    synchronized void reported(long id) {
        getWritableDatabase().execSQL("UPDATE reports SET told = 1 WHERE id = ?", new Object[]{id});
    }

    public static final class Line {
        public String number, step, reason;
        public long at;
    }

    /** The newest texts, for the screen. */
    public synchronized List<Line> lines() {
        List<Line> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT number, step, reason, at FROM jobs ORDER BY at DESC LIMIT 20", null)) {
            while (c.moveToNext()) {
                Line l = new Line();
                l.number = c.getString(0);
                l.step = c.getString(1);
                l.reason = c.getString(2);
                l.at = c.getLong(3);
                out.add(l);
            }
        }
        return out;
    }
}
