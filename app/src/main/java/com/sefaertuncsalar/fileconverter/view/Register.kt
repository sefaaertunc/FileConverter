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
import com.sefaertuncsalar.fileconverter.databinding.FragmentRegisterBinding
import com.sefaertuncsalar.fileconverter.modul.RegisterRequest
import com.sefaertuncsalar.fileconverter.modul.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Register : Fragment() {

    private var _binding: FragmentRegisterBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRegisterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnRegister.setOnClickListener { doRegister(it) }
    }

    private fun doRegister(view: View) {
        val email = binding.userTextRegister.text?.toString()?.trim().orEmpty()
        val password = binding.passwordTextRegister.text?.toString().orEmpty()

        if (email.isBlank() || password.length < 6) {
            toast("Email ve en az 6 karakter şifre gir")
            return
        }

        binding.btnRegister.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val body = RegisterRequest(email = email, password = password)

                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.register(body)
                }

                if (!response.isSuccessful || response.body() == null) {
                    val err = response.errorBody()?.string()?.take(300)
                    toast("Register hata: ${response.code()} ${err ?: ""}".trim())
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

                toast("Kayıt başarılı ✅ (${data.user.credits} kredi tanımlandı)")

                // Login ekranına geç
                val action = RegisterDirections.actionRegisterToLogin()
                Navigation.findNavController(view).navigate(action)

            } catch (e: Exception) {
                e.printStackTrace()
                toast("Hata: ${e.message}")
            } finally {
                binding.btnRegister.isEnabled = true
            }
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
