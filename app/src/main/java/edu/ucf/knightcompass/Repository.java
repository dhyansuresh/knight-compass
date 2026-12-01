package edu.ucf.knightcompass;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import android.util.Patterns;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class Repository {
    private static Repository instance;
    private final SharedPreferences preferences;

    //AA Function for opening the shared repository
    static synchronized Repository get(Context context) {
        if (instance == null) instance = new Repository(context.getApplicationContext());
        return instance;
    }

    //AA Function for loading local data and the demo account
    private Repository(Context context) {
        preferences = context.getSharedPreferences("repository", Context.MODE_PRIVATE);
        if (!preferences.contains("user.test@ucf.edu.first")) {
            addUser("test@ucf.edu", "Test", "Knight", "demo123");
        }
    }

    //AA Function for normalizing an email
    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    //AA Function for validating the UCF email domain
    static boolean isUcfEmail(String email) {
        String value = normalize(email);
        return value.length() <= 254 && Patterns.EMAIL_ADDRESS.matcher(value).matches()
                && value.substring(value.lastIndexOf('@') + 1).equals("ucf.edu");
    }

    //AA Function for looking up a UCF user
    User login(String email) {
        if (!isUcfEmail(email)) throw new IllegalArgumentException("Please use your @ucf.edu email.");
        String value = normalize(email);
        String first = preferences.getString("user." + value + ".first", null);
        String last = preferences.getString("user." + value + ".last", null);
        return new User(value, first, last, first == null || last == null);
    }

    //AA Function for validating a profile name
    static String validName(String value) {
        String name = value == null ? "" : value.trim().replaceAll("\\s+", " ");
        if (name.isEmpty() || name.length() > 50 || !name.matches("[\\p{L}\\p{M}]+(?:[ '’-][\\p{L}\\p{M}]+)*")) {
            throw new IllegalArgumentException("Use 1–50 letters, spaces, apostrophes, or hyphens for each name.");
        }
        return name;
    }

    //AA Function for saving a user profile
    synchronized void addUser(String email, String firstName, String lastName) {
        User user = login(email);
        String first = validName(firstName);
        String last = validName(lastName);
        store(preferences.edit().putString("user." + user.email + ".first", first)
                .putString("user." + user.email + ".last", last));
    }

    //AA Function for creating a local account with a password
    synchronized void addUser(String email, String firstName, String lastName, String password) {
        User user = login(email);
        if (!user.isNew) throw new IllegalArgumentException("This account already exists. Please log in.");
        String first = validName(firstName);
        String last = validName(lastName);
        validatePassword(password);
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = derive(password, salt);
        store(preferences.edit().putString("user." + user.email + ".first", first)
                .putString("user." + user.email + ".last", last)
                .putString("user." + user.email + ".salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("user." + user.email + ".hash", Base64.encodeToString(hash, Base64.NO_WRAP)));
        Arrays.fill(hash, (byte) 0);
    }

    //AA Function for validating password length
    static void validatePassword(String password) {
        if (password == null || password.length() < 6 || password.length() > 128 || password.trim().isEmpty()) {
            throw new IllegalArgumentException("Use a password with 6–128 characters.");
        }
    }

    //AA Function for checking the local password
    void checkPassword(String email, String password) {
        User user = login(email);
        validatePassword(password);
        String salt = preferences.getString("user." + user.email + ".salt", null);
        String hash = preferences.getString("user." + user.email + ".hash", null);
        if (user.isNew || salt == null || hash == null) {
            throw new IllegalArgumentException("No password is available for this account.");
        }
        byte[] candidate = derive(password, Base64.decode(salt, Base64.NO_WRAP));
        boolean correct = MessageDigest.isEqual(candidate, Base64.decode(hash, Base64.NO_WRAP));
        Arrays.fill(candidate, (byte) 0);
        if (!correct) throw new IllegalArgumentException("Incorrect password. Please try again.");
    }

    //AA Function for deriving a salted password hash
    private static byte[] derive(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Password protection is unavailable on this device.", error);
        } finally {
            spec.clearPassword();
        }
    }

    //AA Function for reading sample events
    List<Event> getEvents(boolean weekend) {
        List<Event> result = new ArrayList<>();
        for (int i = weekend ? 3 : 0; i < (weekend ? 6 : 3); i++) result.add(Event.ALL[i]);
        return result;
    }

    //AA Function for finding an event
    Event getEvent(String eventId) {
        for (Event event : Event.ALL) if (event.id.equals(eventId)) return event;
        return null;
    }

    //AA Function for saving an event for a user
    synchronized void save(String email, String eventId) {
        User user = login(email);
        if (user.isNew || getEvent(eventId) == null) throw new IllegalArgumentException("User or event not found.");
        Set<String> saved = new HashSet<>(preferences.getStringSet("saved." + user.email, new HashSet<>()));
        saved.add(eventId);
        store(preferences.edit().putStringSet("saved." + user.email, saved));
    }

    //AA Function for removing a saved event
    synchronized void unsave(String email, String eventId) {
        String value = login(email).email;
        Set<String> saved = new HashSet<>(preferences.getStringSet("saved." + value, new HashSet<>()));
        saved.remove(eventId);
        store(preferences.edit().putStringSet("saved." + value, saved));
    }

    //AA Function for checking a saved event
    boolean isSaved(String email, String eventId) {
        return preferences.getStringSet("saved." + normalize(email), new HashSet<>()).contains(eventId);
    }

    //AA Function for listing a users saved events
    List<Event> getSavedEvents(String email) {
        List<Event> result = new ArrayList<>();
        for (Event event : Event.ALL) if (isSaved(email, event.id)) result.add(event);
        return result;
    }

    //AA Function for checking persistent writes
    private void store(SharedPreferences.Editor editor) {
        if (!editor.commit()) throw new IllegalStateException("Could not save your data. Please try again.");
    }
}
