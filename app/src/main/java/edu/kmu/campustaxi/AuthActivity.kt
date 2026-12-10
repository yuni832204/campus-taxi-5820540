package edu.kmu.campustaxi

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import edu.kmu.campustaxi.databinding.ActivityAuthBinding
import edu.kmu.campustaxi.databinding.ActivityWelcomeBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class AuthActivity : AppCompatActivity() {
    private val services get() = application as TaxiApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (services.configError == null && services.auth.currentUser != null) enter()
        else welcome()
    }

    private fun enter() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun welcome() {
        val b = ActivityWelcomeBinding.inflate(layoutInflater)
        b.signIn.setOnClickListener { form(false) }
        b.register.setOnClickListener { form(true) }
        b.configError.text = services.configError.orEmpty()
        setContentView(b.root)
        b.root.systemPadding()
    }

    private fun form(register: Boolean) {
        val b = ActivityAuthBinding.inflate(layoutInflater)
        b.formTitle.text = if (register) "Create account" else "Sign in"
        b.confirmationBox.visibility = if (register) View.VISIBLE else View.GONE
        val email = Field(b.emailBox, b.email)
        val password = Field(b.passwordBox, b.password)
        val confirmation = if (register) Field(b.confirmationBox, b.confirmation) else null
        val status = b.authStatus
        var busy = false
        val submit = b.submit
        submit.text = if (register) "Register" else "Sign in"

        submit.setOnClickListener {
            if (busy) return@setOnClickListener
            email.box.error = null
            password.box.error = null
            confirmation?.box?.error = null
            val e = email.edit.text.toString().trim()
            val p = password.edit.text.toString()
            when {
                !android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches() ->
                    email.box.error = "Enter a valid email"
                p.isEmpty() ->
                    password.box.error = "Enter your password"
                register && p != confirmation?.edit?.text.toString() ->
                    confirmation?.box?.error = "Passwords do not match"
                services.configError != null ->
                    status.text = services.configError
                else -> lifecycleScope.launch {
                    busy = true
                    submit.isEnabled = false
                    status.text = "Please wait..."
                    try {
                        if (register) services.auth.createUserWithEmailAndPassword(e, p).await()
                        else services.auth.signInWithEmailAndPassword(e, p).await()
                        enter()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        android.util.Log.e("AuthActivity", "Auth failed", error)
                        status.text =
                            "Could not sign in/register. (${BuildConfig.API_KEY.take(8)}... / ${error.localizedMessage ?: error.javaClass.simpleName})"
                    } finally {
                        busy = false
                        submit.isEnabled = true
                    }
                }
            }
        }

        b.reset.setOnClickListener {
            val e = email.edit.text.toString().trim()
            if (services.configError == null && android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()) {
                lifecycleScope.launch {
                    try {
                        services.auth.sendPasswordResetEmail(e).await()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        /* Deliberately use neutral feedback. */
                    }
                    status.text = "If this address can receive a reset, check its inbox. You can retry after checking connectivity."
                }
            } else {
                email.box.error = "Enter valid email and finish Firebase setup"
            }
        }

        b.switchForm.text = if (register) "Already registered? Sign in" else "Create account"
        b.switchForm.setOnClickListener { if (!busy) form(!register) }
        b.welcome.setOnClickListener { if (!busy) welcome() }
        setContentView(b.root)
        b.root.systemPadding()
    }
}