package edu.ucf.knightcompass;

import android.content.Context;
import android.content.SharedPreferences;

final class Session {
    private final SharedPreferences preferences;

    //AA Function for opening the local session
    Session(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences("session", Context.MODE_PRIVATE);
    }

    //AA Function for saving the signed in user
    void save(String email, String firstName) {
        if (!preferences.edit().putString("email", email).putString("firstName", firstName).commit()) {
            throw new IllegalStateException("Could not save your session. Please try again.");
        }
    }

    //AA Function for checking the session
    boolean isLoggedIn() {
        return !email().isEmpty() && !firstName().isEmpty();
    }

    //AA Function for reading the signed in email
    String email() {
        return preferences.getString("email", "");
    }

    //AA Function for reading the first name
    String firstName() {
        return preferences.getString("firstName", "");
    }

    //AA Function for logging out
    void logout() {
        if (!preferences.edit().clear().commit()) {
            throw new IllegalStateException("Could not log out. Please try again.");
        }
    }
}
