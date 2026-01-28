package com.sefaertuncsalar.fileconverter.view

import android.content.Context
import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.navigation.Navigation
import com.sefaertuncsalar.fileconverter.databinding.FragmentLoginBinding
import com.sefaertuncsalar.fileconverter.modul.LoginRequest
import com.sefaertuncsalar.fileconverter.modul.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Login : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.loginButton.setOnClickListener { doLogin(it) }
        binding.registerButton.setOnClickListener { goRegister(it) }
    }

    private fun doLogin(view: View) {
        val email = binding.userTextLogin.text?.toString()?.trim().orEmpty()
        val password = binding.passwordTextLogin.text?.toString().orEmpty()

        if (email.isBlank() || password.isBlank()) {
            toast("Email ve şifre gir")
            return
        }

        binding.loginButton.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val body = LoginRequest(email = email, password = password)

                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.login(body)
                }

                if (!response.isSuccessful || response.body() == null) {
                    val err = response.errorBody()?.string()?.take(300)
                    toast("Login hata: ${response.code()} ${err ?: ""}".trim())
                    return@launch
                }

                val data = response.body()!!

                // ✅ TOKEN + KREDİ + PLAN KAYDET (tek seferde)
                val prefs = requireContext().getSharedPreferences("auth_prefs", Context.MODE_PRIVATE)
                prefs.edit()
                    .putString("token", data.accessToken)
                    .putInt("credits", data.user.credits)
                    .putString("plan", data.user.plan)
                    .apply()

                toast("Giriş başarılı ✅")

                // Converter ekranına git
                val action = LoginDirections.actionLoginToConverter()
                Navigation.findNavController(view).navigate(action)

            } catch (e: Exception) {
                e.printStackTrace()
                toast("Hata: ${e.message}")
            } finally {
                binding.loginButton.isEnabled = true
            }
        }
    }

    private fun goRegister(view: View) {
        val action = LoginDirections.actionLoginToRegister()
        Navigation.findNavController(view).navigate(action)
    }

    private fun toast(msg: String) {
        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
