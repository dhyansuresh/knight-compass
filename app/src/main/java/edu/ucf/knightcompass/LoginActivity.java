package edu.ucf.knightcompass;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LoginActivity extends Activity {
    private EditText email;
    private EditText password;
    private EditText firstName;
    private EditText lastName;
    private Button submit;
    private AlertDialog profileDialog;
    private String pendingEmail;
    private boolean busy;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    //AA Function for opening the login form
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_login);
        email = findViewById(R.id.email);
        password = findViewById(R.id.password);
        submit = findViewById(R.id.submit);
        findViewById(R.id.back).setOnClickListener(v -> finish());
        submit.setOnClickListener(v -> login());
        if (state != null && state.getString("pendingEmail") != null) {
            pendingEmail = state.getString("pendingEmail");
            showProfile(state.getString("first", ""), state.getString("last", ""));
        }
    }

    //AA Function for retaining form input during rotation
    @Override protected void onSaveInstanceState(Bundle state) {
        if (profileDialog != null && profileDialog.isShowing()) {
            state.putString("pendingEmail", pendingEmail);
            state.putString("first", firstName.getText().toString());
            state.putString("last", lastName.getText().toString());
        }
        super.onSaveInstanceState(state);
    }

    //AA Function for validating login input
    private void login() {
        if (busy) return;
        email.setError(null);
        password.setError(null);
        String value = email.getText().toString().trim();
        if (!Repository.isUcfEmail(value)) {
            email.setError("Please use your @ucf.edu email.");
            email.requestFocus();
            feedback("Please use your @ucf.edu email.");
            return;
        }
        String secret = password.getText().toString();
        try {
            Repository.validatePassword(secret);
        } catch (IllegalArgumentException error) {
            password.setError(error.getMessage());
            password.requestFocus();
            feedback(error.getMessage());
            return;
        }
        setBusy(true);
        worker.execute(() -> {
            try {
                Repository repository = Repository.get(this);
                User user = repository.login(value);
                if (!user.isNew) repository.checkPassword(user.email, secret);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setBusy(false);
                    if (user.isNew) {
                        pendingEmail = user.email;
                        showProfile("", "");
                    } else completeLogin(user);
                });
            } catch (IllegalArgumentException | IllegalStateException error) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setBusy(false);
                    password.setError(error.getMessage());
                    feedback(error.getMessage());
                });
            }
        });
    }

    //AA Function for requesting a new users name
    private void showProfile(String first, String last) {
        View form = getLayoutInflater().inflate(R.layout.dialog_profile, null);
        firstName = form.findViewById(R.id.first_name);
        lastName = form.findViewById(R.id.last_name);
        firstName.setText(first);
        lastName.setText(last);
        profileDialog = new AlertDialog.Builder(this).setTitle("Welcome, Knight!")
                .setMessage("Add your name to create your local account.").setView(form)
                .setPositiveButton("Create Account", null).setNegativeButton("Cancel", null).create();
        profileDialog.setOnShowListener(d -> profileDialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> createAccount()));
        profileDialog.show();
    }

    //AA Function for creating the local account
    private void createAccount() {
        if (busy) return;
        String first;
        String last;
        try {
            first = Repository.validName(firstName.getText().toString());
        } catch (IllegalArgumentException error) {
            firstName.setError(error.getMessage());
            firstName.requestFocus();
            feedback(error.getMessage());
            return;
        }
        try {
            last = Repository.validName(lastName.getText().toString());
        } catch (IllegalArgumentException error) {
            lastName.setError(error.getMessage());
            lastName.requestFocus();
            feedback(error.getMessage());
            return;
        }
        String secret = password.getText().toString();
        try {
            Repository.validatePassword(secret);
        } catch (IllegalArgumentException error) {
            profileDialog.dismiss();
            password.setError(error.getMessage());
            feedback(error.getMessage());
            return;
        }
        setBusy(true);
        profileDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        profileDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
        profileDialog.setCancelable(false);
        worker.execute(() -> {
            try {
                Repository repository = Repository.get(this);
                if (repository.login(pendingEmail).isNew) repository.addUser(pendingEmail, first, last, secret);
                else repository.checkPassword(pendingEmail, secret);
                User user = repository.login(pendingEmail);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    profileDialog.dismiss();
                    setBusy(false);
                    completeLogin(user);
                });
            } catch (IllegalArgumentException | IllegalStateException error) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setBusy(false);
                    profileDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    profileDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                    profileDialog.setCancelable(true);
                    feedback(error.getMessage());
                });
            }
        });
    }

    //AA Function for saving a successful login
    private void completeLogin(User user) {
        try {
            new Session(this).save(user.email, user.firstName);
            feedback("Welcome, " + user.firstName + "!");
            finish();
        } catch (IllegalStateException error) {
            feedback(error.getMessage());
        }
    }

    //AA Function for updating the login progress state
    private void setBusy(boolean value) {
        busy = value;
        submit.setEnabled(!value);
        submit.setText(value ? "Please wait…" : "Log in / Sign up");
    }

    //AA Function for displaying login feedback
    private void feedback(String message) {
        Feedback.show(this, message);
    }

    //AA Function for closing the form worker
    @Override protected void onDestroy() {
        worker.shutdown();
        if (profileDialog != null) profileDialog.dismiss();
        super.onDestroy();
    }
}
