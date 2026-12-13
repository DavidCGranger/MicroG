/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package android.accounts;

import android.os.Parcel;
import android.os.Parcelable;

/** See AccountManager. */
public class Account implements Parcelable {
    public final String name;
    public final String type;

    public Account(String name, String type) {
        if (name == null || name.length() == 0) throw new IllegalArgumentException("the name must not be empty: " + name);
        if (type == null || type.length() == 0) throw new IllegalArgumentException("the type must not be empty: " + type);
        this.name = name;
        this.type = type;
    }

    public Account(Parcel in) {
        this(in.readString(), in.readString());
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Account && name.equals(((Account) other).name) && type.equals(((Account) other).type);
    }

    @Override
    public int hashCode() {
        return 31 * name.hashCode() + type.hashCode();
    }

    @Override
    public String toString() {
        return "Account {name=" + name + ", type=" + type + "}";
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel out, int flags) {
        out.writeString(name);
        out.writeString(type);
    }

    public static final Creator<Account> CREATOR = new Creator<Account>() {
        @Override
        public Account createFromParcel(Parcel in) {
            return new Account(in);
        }

        @Override
        public Account[] newArray(int size) {
            return new Account[size];
        }
    };
}
