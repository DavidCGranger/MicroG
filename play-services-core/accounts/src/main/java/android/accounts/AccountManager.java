/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package android.accounts;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * What this app uses of Android's account manager, for Android 1.5 and 1.6, which have none: from
 * Android 2.0 on the system's class is found first, and this one is never used. The accounts are kept
 * in this app's own database, for its processes only; like the system, not encrypted.
 */
public class AccountManager {
    /** The values of an account: its PASSWORD (there is one for each account), its DATA, its TOKENs. */
    private static final int PASSWORD = 0, DATA = 1, TOKEN = 2;
    private static final String ENTRIES = "entries";
    private static final String ACCOUNT = "name=? AND type=?";
    private static final String ENTRY = ACCOUNT + " AND kind=? AND key=?";

    private static AccountManager instance;

    private final Context context;

    private AccountManager(Context context) {
        this.context = context;
    }

    public static synchronized AccountManager get(Context context) {
        if (context == null) throw new IllegalArgumentException("context is null");
        if (instance == null) {
            Context application = context.getApplicationContext();
            instance = new AccountManager(application != null ? application : context);
        }
        return instance;
    }

    public synchronized Account[] getAccountsByType(String type) {
        List<Account> accounts = new ArrayList<Account>();
        Database database = new Database(context);
        try {
            Cursor cursor = database.getReadableDatabase().query(ENTRIES, new String[]{"name", "type"},
                    type == null ? "kind=0" : "kind=0 AND type=?", type == null ? null : new String[]{type}, null, null, "rowid");
            try {
                while (cursor.moveToNext()) accounts.add(new Account(cursor.getString(0), cursor.getString(1)));
            } finally {
                cursor.close();
            }
        } finally {
            database.close();
        }
        return accounts.toArray(new Account[accounts.size()]);
    }

    public Account[] getAccounts() {
        return getAccountsByType(null);
    }

    public synchronized boolean addAccountExplicitly(Account account, String password, android.os.Bundle userdata) {
        if (exists(account)) return false;
        put(account, PASSWORD, "", password);
        if (userdata != null) {
            for (String key : userdata.keySet()) put(account, DATA, key, userdata.getString(key));
        }
        return true;
    }

    public synchronized boolean removeAccountExplicitly(Account account) {
        Database database = new Database(context);
        try {
            return database.getWritableDatabase().delete(ENTRIES, ACCOUNT, new String[]{account.name, account.type}) > 0;
        } finally {
            database.close();
        }
    }

    public String getPassword(Account account) {
        return get(account, PASSWORD, "");
    }

    public synchronized void setPassword(Account account, String password) {
        if (!exists(account)) return;
        put(account, PASSWORD, "", password);
        // (As the system does: the tokens were the old password's.)
        Database database = new Database(context);
        try {
            database.getWritableDatabase().delete(ENTRIES, ACCOUNT + " AND kind=2", new String[]{account.name, account.type});
        } finally {
            database.close();
        }
    }

    public void clearPassword(Account account) {
        setPassword(account, null);
    }

    public String getUserData(Account account, String key) {
        return get(account, DATA, key);
    }

    public synchronized void setUserData(Account account, String key, String value) {
        if (exists(account)) put(account, DATA, key, value);
    }

    public String peekAuthToken(Account account, String type) {
        return get(account, TOKEN, type);
    }

    public synchronized void setAuthToken(Account account, String type, String token) {
        if (exists(account)) put(account, TOKEN, type, token);
    }

    public synchronized void invalidateAuthToken(String type, String token) {
        if (token == null) return;
        Database database = new Database(context);
        try {
            database.getWritableDatabase().delete(ENTRIES, "type=? AND kind=2 AND value=?", new String[]{type, token});
        } finally {
            database.close();
        }
    }

    /** Only there as it is called for newer versions of Android. */
    public boolean setAccountVisibility(Account account, String packageName, int visibility) {
        return false;
    }

    private boolean exists(Account account) {
        for (Account existing : getAccountsByType(account.type)) {
            if (existing.equals(account)) return true;
        }
        return false;
    }

    private synchronized String get(Account account, int kind, String key) {
        Database database = new Database(context);
        try {
            Cursor cursor = database.getReadableDatabase().query(ENTRIES, new String[]{"value"}, ENTRY,
                    new String[]{account.name, account.type, String.valueOf(kind), key}, null, null, null);
            try {
                return cursor.moveToNext() && !cursor.isNull(0) ? cursor.getString(0) : null;
            } finally {
                cursor.close();
            }
        } finally {
            database.close();
        }
    }

    private void put(Account account, int kind, String key, String value) {
        ContentValues values = new ContentValues();
        values.put("name", account.name);
        values.put("type", account.type);
        values.put("kind", kind);
        values.put("key", key);
        values.put("value", value);
        Database database = new Database(context);
        try {
            SQLiteDatabase writable = database.getWritableDatabase();
            // (Not replaced if it is there: that would change the accounts' order.)
            if (writable.update(ENTRIES, values, ENTRY, new String[]{account.name, account.type, String.valueOf(kind), key}) == 0) {
                writable.insertOrThrow(ENTRIES, null, values);
            }
        } finally {
            database.close();
        }
    }

    /** (Opened for each use: the sign-in page runs in a process of its own.) */
    private static final class Database extends SQLiteOpenHelper {
        Database(Context context) {
            super(context, "accounts.db", null, 1);
        }

        @Override
        public void onCreate(SQLiteDatabase database) {
            database.execSQL("CREATE TABLE " + ENTRIES + " (name TEXT NOT NULL, type TEXT NOT NULL, kind INTEGER NOT NULL,"
                    + " key TEXT NOT NULL, value TEXT, UNIQUE (name, type, kind, key))");
        }

        @Override
        public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
        }
    }
}
