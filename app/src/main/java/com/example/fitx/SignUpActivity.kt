package com.example.fitx

import android.content.Intent
import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class SignUpActivity : AppCompatActivity() {

    // Variables to keep track of if the password is visible or hidden
    private var isPasswordVisible = false
    private var isConfirmPasswordVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up) // Make sure your XML file is named 'activity_sign_up.xml'

        // 1. Find all the views from your XML
        val etFullName = findViewById<EditText>(R.id.etFullName)
        val etPhone = findViewById<EditText>(R.id.etPhone)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val ivPassToggle = findViewById<ImageView>(R.id.ivPassToggle)
        val etConfirmPassword = findViewById<EditText>(R.id.etConfirmPassword)
        val ivConfirmPassToggle = findViewById<ImageView>(R.id.ivConfirmPassToggle)
        val cbTerms = findViewById<CheckBox>(R.id.cbTerms)
        val btnSignUp = findViewById<Button>(R.id.btnSignUp)
        val tvLoginLink = findViewById<TextView>(R.id.tvLoginLink)

        // 2. Setup the "Eye" icon click for the main Password
        ivPassToggle.setOnClickListener {
            isPasswordVisible = !isPasswordVisible // Flip the state (true -> false, or false -> true)
            togglePasswordVisibility(etPassword, ivPassToggle, isPasswordVisible)
        }

        // 3. Setup the "Eye" icon click for Confirm Password
        ivConfirmPassToggle.setOnClickListener {
            isConfirmPasswordVisible = !isConfirmPasswordVisible
            togglePasswordVisibility(etConfirmPassword, ivConfirmPassToggle, isConfirmPasswordVisible)
        }

        // 4. Handle the Sign Up Button
        btnSignUp.setOnClickListener {
            val name = etFullName.text.toString().trim()
            val phone = etPhone.text.toString().trim()
            val pass = etPassword.text.toString().trim()
            val confirmPass = etConfirmPassword.text.toString().trim()

            // CHECK: Are any fields empty?
            if (name.isEmpty() || phone.isEmpty() || pass.isEmpty() || confirmPass.isEmpty()) {
                Toast.makeText(this, "Please fill in all details", Toast.LENGTH_SHORT).show()
            }
            // CHECK: Do passwords match?
            else if (pass != confirmPass) {
                Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show()
            }
            // CHECK: Is the Terms box checked?
            else if (!cbTerms.isChecked) {
                Toast.makeText(this, "Please agree to the Terms & Privacy Policy", Toast.LENGTH_SHORT).show()
            }
            else {
                // SUCCESS: Move to the Gender Selection screen
                val intent = Intent(this, GenderSelectActivity::class.java)
                intent.putExtra("USER_NAME", name) // Pass the name to the next screen if needed
                startActivity(intent)
                finish() // Close the Sign Up screen so back button doesn't return here
            }
        }

        // 5. Handle the "Login" link at the bottom
        tvLoginLink.setOnClickListener {
            val intent = Intent(this, LoginActivity::class.java)
            startActivity(intent)
            finish()
        }
    }

    // A helper function to change the password field from dots (***) to text (abc)
    private fun togglePasswordVisibility(editText: EditText, icon: ImageView, isVisible: Boolean) {
        if (isVisible) {
            // Show the password
            editText.transformationMethod = HideReturnsTransformationMethod.getInstance()
            icon.alpha = 1.0f // Make icon fully visible
        } else {
            // Hide the password
            editText.transformationMethod = PasswordTransformationMethod.getInstance()
            icon.alpha = 0.5f // Make icon slightly transparent to show it's "off"
        }
        // Move the typing cursor to the end of the text
        editText.setSelection(editText.text.length)
    }
}