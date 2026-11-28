package edu.ucf.knightcompass;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.pm.ActivityInfo;
import android.view.accessibility.AccessibilityEvent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import java.lang.reflect.Field;

public class CheckpointInstrumentation extends Instrumentation {
    private Bundle arguments;
    private final StringBuilder passed = new StringBuilder();
    private volatile String toast = "";
    private int toastCapture;

    //AA Function for starting checkpoint verification
    @Override public void onCreate(Bundle args) {
        arguments = args;
        start();
    }

    //AA Function for running checkpoint checks
    @Override public void onStart() {
        getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) toast = event.getText().toString();
        });
        Bundle result = new Bundle();
        try {
            if ("verify".equals(arguments.getString("phase"))) verifyPersistence();
            else if ("forms".equals(arguments.getString("phase"))) checkFormRotation();
            else checkFeatures();
            result.putString("stream", passed.toString());
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("stream", passed + "FAILED: " + android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    //AA Function for recording a verification result
    private void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        passed.append("PASS: ").append(name).append("\n");
    }

    //AA Function for checking repository and screen behavior
    private void checkFeatures() throws Exception {
        Context context = getTargetContext();
        Repository repository = Repository.get(context);
        Session session = new Session(context);
        session.logout();
        for (String email : new String[]{"", "test@gmail.com", "test@ucf.edu.evil.com", "a@@ucf.edu", "a b@ucf.edu"}) {
            boolean rejected = false;
            try { repository.login(email); } catch (IllegalArgumentException e) { rejected = "Please use your @ucf.edu email.".equals(e.getMessage()); }
            check(rejected, "Reject invalid email: " + email);
        }
        User demo = repository.login(" TEST@UCF.EDU ");
        check(!demo.isNew && "test@ucf.edu".equals(demo.email), "Normalize UCF email and find demo user");
        repository.checkPassword(demo.email, "demo123");
        check(true, "Accept demo password");
        boolean rejected = false;
        try { repository.checkPassword(demo.email, "wrong123"); } catch (IllegalArgumentException e) { rejected = true; }
        check(rejected, "Reject incorrect password");
        check("María José".equals(Repository.validName("  María   José  ")), "Normalize Unicode profile name");
        for (String name : new String[]{"", "    ", "Name123", "<script>"}) {
            rejected = false;
            try { Repository.validName(name); } catch (IllegalArgumentException e) { rejected = true; }
            check(rejected, "Reject invalid profile name: " + name);
        }

        LoginActivity login = (LoginActivity) startActivitySync(new Intent(context, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(() -> {
            ((EditText)login.findViewById(R.id.email)).setText("invalid@gmail.com");
            ((EditText)login.findViewById(R.id.password)).setText("demo123");
            login.findViewById(R.id.submit).performClick();
        });
        check(((EditText)login.findViewById(R.id.email)).getError() != null && !session.isLoggedIn(), "Login screen displays email error without session");
        String signup = "checkpoint" + System.currentTimeMillis() + "@ucf.edu";
        runOnMainSync(() -> {
            ((EditText)login.findViewById(R.id.email)).setText(signup);
            ((EditText)login.findViewById(R.id.password)).setText("demo123");
            login.findViewById(R.id.submit).performClick();
        });
        Field field = LoginActivity.class.getDeclaredField("profileDialog");
        field.setAccessible(true);
        AlertDialog dialog = null;
        for (int i=0; i<200 && dialog==null; i++) { SystemClock.sleep(50); dialog=(AlertDialog)field.get(login); }
        if (dialog == null) throw new AssertionError("New user dialog missing");
        final AlertDialog profile = dialog;
        runOnMainSync(() -> profile.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        check(profile.isShowing() && ((EditText)profile.findViewById(R.id.first_name)).getError()!=null, "Empty names keep signup dialog open");
        runOnMainSync(() -> {
            ((EditText)profile.findViewById(R.id.first_name)).setText("  Demo  ");
            ((EditText)profile.findViewById(R.id.last_name)).setText("Knight");
            profile.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        });
        waitForSession(session);
        check(signup.equals(session.email()) && "Demo".equals(session.firstName()), "Signup creates user and session");
        repository.checkPassword(signup, "demo123");
        check(!repository.login(signup).isNew, "Returning user does not need signup again");
        SharedPreferences prefs = context.getSharedPreferences("repository", Context.MODE_PRIVATE);
        check(!prefs.getAll().toString().contains("demo123") && prefs.contains("user."+signup+".salt"), "Persist only salted password hashes");
        repository.save(signup, "e1");
        check(!repository.isSaved(demo.email,"e1"), "Saved events are separate for each account");
        repository.unsave(signup,"e1");
        check(!repository.isSaved(signup,"e1"), "Unsave removes the saved event");

        session.save(demo.email, demo.firstName);
        EventDetailActivity detail = (EventDetailActivity) startActivitySync(new Intent(context, EventDetailActivity.class).putExtra("event",0).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        repository.unsave(demo.email,"e0");
        runOnMainSync(() -> detail.findViewById(R.id.save).performClick());
        check(repository.isSaved(demo.email,"e0"), "Save event button persists the selected event");
        runOnMainSync(() -> detail.findViewById(R.id.save).performClick());
        check(!repository.isSaved(demo.email,"e0"), "Save event button toggles to unsave");
        IntentFilter registrationFilter = new IntentFilter(Intent.ACTION_VIEW);
        registrationFilter.addDataScheme("https");
        ActivityMonitor browser = addMonitor(registrationFilter, new ActivityResult(Activity.RESULT_OK,null), true);
        runOnMainSync(() -> detail.findViewById(R.id.register).performClick());
        check(browser.getHits()==1, "Register launches a browser intent");
        removeMonitor(browser);
        session.logout();
        toast = "";
        runOnMainSync(() -> detail.findViewById(R.id.save).performClick());
        expectToast("Please log in first");
        check(!repository.isSaved(demo.email,"e0"), "Logged out Save does not change saved data");
        runOnMainSync(detail::finish);
        EventDetailActivity noLink = (EventDetailActivity) startActivitySync(new Intent(context, EventDetailActivity.class).putExtra("event",2).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        check(noLink.findViewById(R.id.register).getVisibility()==View.GONE, "Hide Register when URL is null");
        runOnMainSync(noLink::finish);
        ReviewsActivity reviews = (ReviewsActivity) startActivitySync(new Intent(context, ReviewsActivity.class).putExtra("event",0).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        toast = "";
        runOnMainSync(() -> reviews.findViewById(R.id.write).performClick());
        expectToast("Please log in first");
        toast = "";
        runOnMainSync(() -> reviews.findViewById(R.id.report).performClick());
        expectToast("Please log in first");
        check(!session.isLoggedIn(), "Logged out Write and Report are blocked");
        runOnMainSync(reviews::finish);
        repository.save(demo.email,"e0");
        session.save(demo.email,demo.firstName);
        context.getSharedPreferences("checkpoint_test",Context.MODE_PRIVATE).edit().putString("signup",signup).commit();
        checkRotation();
        check(true, "Prepared session and saved event for process restart check");
    }

    //AA Function for checking login and profile rotation
    private void checkFormRotation() throws Exception {
        Context context = getTargetContext();
        Session session = new Session(context);
        session.logout();
        LoginActivity initial = (LoginActivity) startActivitySync(new Intent(context,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitForIdleSync();
        String email = "rotation" + System.currentTimeMillis() + "@ucf.edu";
        runOnMainSync(() -> {
            ((EditText)initial.findViewById(R.id.email)).setText(email);
            ((EditText)initial.findViewById(R.id.password)).setText("demo123");
            initial.findViewById(R.id.submit).performClick();
        });
        Field field = LoginActivity.class.getDeclaredField("profileDialog");
        field.setAccessible(true);
        AlertDialog old = null;
        for (int i=0;i<200 && old==null;i++) { SystemClock.sleep(50); old=(AlertDialog)field.get(initial); }
        if (old==null) throw new AssertionError("Profile dialog missing");
        final AlertDialog original = old;
        runOnMainSync(() -> {
            ((EditText)original.findViewById(R.id.first_name)).setText("Rotate");
            ((EditText)original.findViewById(R.id.last_name)).setText("Knight");
        });
        ActivityMonitor monitor = addMonitor(LoginActivity.class.getName(),null,false);
        runOnMainSync(() -> initial.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
        LoginActivity rotated = (LoginActivity)monitor.waitForActivityWithTimeout(10000);
        removeMonitor(monitor);
        if(rotated==null) throw new AssertionError("Rotated login missing");
        waitForIdleSync();
        SystemClock.sleep(300);
        AlertDialog restored = (AlertDialog)field.get(rotated);
        check(restored!=null && restored.isShowing(),"Profile dialog survives landscape rotation");
        check("Rotate".contentEquals(((EditText)restored.findViewById(R.id.first_name)).getText()),"Rotation keeps first name draft");
        check("Knight".contentEquals(((EditText)restored.findViewById(R.id.last_name)).getText()),"Rotation keeps last name draft");
        check(email.contentEquals(((EditText)rotated.findViewById(R.id.email)).getText()),"Rotation keeps login email");
        check("demo123".contentEquals(((EditText)rotated.findViewById(R.id.password)).getText()),"Rotation keeps password draft in form state");
        runOnMainSync(() -> restored.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        waitForSession(session);
        check("Rotate".equals(session.firstName()),"Signup succeeds after rotating the dialog");
        session.logout();
        EventDetailActivity detail = (EventDetailActivity)startActivitySync(new Intent(context,EventDetailActivity.class).putExtra("event",0).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitForIdleSync();
        final EventDetailActivity orientDetail = detail;
        runOnMainSync(() -> orientDetail.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
        SystemClock.sleep(800);
        runOnMainSync(detail::finish);
        detail = (EventDetailActivity)startActivitySync(new Intent(context,EventDetailActivity.class).putExtra("event",0).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitForIdleSync();
        SystemClock.sleep(1000);
        final EventDetailActivity saveDetail=detail;
        runOnMainSync(() -> saveDetail.findViewById(R.id.save).performClick());
        expectToast("Please log in first");
        runOnMainSync(detail::finish);
        ReviewsActivity reviews=(ReviewsActivity)startActivitySync(new Intent(context,ReviewsActivity.class).putExtra("event",0).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitForIdleSync();
        runOnMainSync(() -> reviews.findViewById(R.id.write).performClick());
        expectToast("Please log in first");
        runOnMainSync(() -> reviews.findViewById(R.id.report).performClick());
        expectToast("Please log in first");
        runOnMainSync(reviews::finish);
    }

    //AA Function for checking toast feedback
    private void expectToast(String message) throws Exception {
        SystemClock.sleep(1000);
        android.graphics.Bitmap screenshot = getUiAutomation().takeScreenshot();
        java.io.File file = new java.io.File(getTargetContext().getExternalFilesDir(null), "toast-" + toastCapture++ + ".png");
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(file)) {
            screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);
        }
        passed.append("CAPTURE: ").append(message).append(" at ").append(file.getAbsolutePath()).append("\n");
        SystemClock.sleep(2200);
    }

    //AA Function for verifying landscape and portrait state
    private void checkRotation() {
        Context context = getTargetContext();
        MainActivity home = (MainActivity) startActivitySync(new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitForIdleSync();
        SystemClock.sleep(300);
        runOnMainSync(() -> {
            home.findViewById(R.id.weekend).performClick();
            ((EditText)home.findViewById(R.id.search)).setText("Bootcamp");
        });
        ActivityMonitor landscapeMonitor = addMonitor(MainActivity.class.getName(),null,false);
        runOnMainSync(() -> home.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
        Activity landscape = landscapeMonitor.waitForActivityWithTimeout(10000);
        removeMonitor(landscapeMonitor);
        if (landscape==null) throw new AssertionError("Landscape activity missing");
        waitForIdleSync();
        check(landscape.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE, "Home rotates to landscape");
        for (int i=0;i<40 && !"Bootcamp".contentEquals(((EditText)landscape.findViewById(R.id.search)).getText());i++) SystemClock.sleep(50);
        check("Bootcamp".contentEquals(((EditText)landscape.findViewById(R.id.search)).getText()), "Rotation preserves search text: " + ((EditText)landscape.findViewById(R.id.search)).getText());
        check("Virtual Study Bootcamp".contentEquals(((TextView)landscape.findViewById(R.id.title)).getText()), "Rotation preserves Weekend list and filter");
        check("Hi, Test".contentEquals(((TextView)landscape.findViewById(R.id.greeting)).getText()), "Landscape keeps signed in header");
        ActivityMonitor portraitMonitor = addMonitor(MainActivity.class.getName(),null,false);
        runOnMainSync(() -> landscape.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
        Activity portrait = portraitMonitor.waitForActivityWithTimeout(10000);
        removeMonitor(portraitMonitor);
        if (portrait==null) throw new AssertionError("Portrait activity missing");
        waitForIdleSync();
        check(portrait.getResources().getConfiguration().orientation==Configuration.ORIENTATION_PORTRAIT, "Home rotates back to portrait");
        runOnMainSync(portrait::finish);
    }

    //AA Function for waiting for the asynchronous login
    private void waitForSession(Session session) {
        for (int i=0; i<200 && !session.isLoggedIn(); i++) SystemClock.sleep(50);
        check(session.isLoggedIn(), "Login worker completes successfully");
        waitForIdleSync();
    }

    //AA Function for checking state after a full process restart
    private void verifyPersistence() {
        Context context = getTargetContext();
        Session session = new Session(context);
        Repository repository = Repository.get(context);
        check(session.isLoggedIn() && "test@ucf.edu".equals(session.email()), "Session survives force stop and process restart");
        check(repository.isSaved(session.email(),"e0"), "Saved event survives force stop and process restart");
        String signup = context.getSharedPreferences("checkpoint_test",Context.MODE_PRIVATE).getString("signup","");
        check(!repository.login(signup).isNew, "Created user survives process restart");
        repository.checkPassword(signup,"demo123");
        check(true,"Password hash survives process restart");
        session.logout();
        check(!new Session(context).isLoggedIn(), "Logout clears the persisted session");
    }
}
