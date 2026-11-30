
package com.apnasevakendra.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 30, 24, 24);
        layout.setBackgroundColor(Color.WHITE);

        TextView title = new TextView(this);
        title.setText("APNA SEVA KENDRA");
        title.setTextSize(25);
        title.setTextColor(Color.rgb(20, 80, 150));
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Customer & Service Management");
        subtitle.setTextSize(16);
        subtitle.setGravity(Gravity.CENTER);
        layout.addView(subtitle);

        EditText customer = new EditText(this);
        customer.setHint("Customer Name");
        layout.addView(customer);

        EditText phone = new EditText(this);
        phone.setHint("Mobile Number");
        phone.setInputType(3);
        layout.addView(phone);

        EditText service = new EditText(this);
        service.setHint("Service Details");
        layout.addView(service);

        Button save = new Button(this);
        save.setText("Save Customer");
        layout.addView(save);

        TextView result = new TextView(this);
        result.setTextSize(16);
        result.setPadding(0, 20, 0, 0);
        layout.addView(result);

        save.setOnClickListener(v -> {
            String name = customer.getText().toString().trim();
            String number = phone.getText().toString().trim();
            String details = service.getText().toString().trim();

            if (name.isEmpty()) {
                customer.setError("Name required");
                return;
            }

            String record = name + " | " + number + " | " + details;
            String old = getPreferences(0).getString("records", "");
            String updated = old + record + "\n";

            getPreferences(0).edit()
                    .putString("records", updated).apply();

            result.setText("Saved successfully!\n\n" + updated);
            customer.setText("");
            phone.setText("");
            service.setText("");
        });

        setContentView(layout);
    }
}
