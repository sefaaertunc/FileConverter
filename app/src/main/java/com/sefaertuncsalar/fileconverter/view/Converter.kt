package com.sefaertuncsalar.fileconverter.view

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.sefaertuncsalar.fileconverter.R
import com.sefaertuncsalar.fileconverter.data.ConverterRepository
import com.sefaertuncsalar.fileconverter.databinding.FragmentConverterBinding
import com.sefaertuncsalar.fileconverter.modul.ConvertUiState
import com.sefaertuncsalar.fileconverter.modul.RetrofitClient
import com.sefaertuncsalar.fileconverter.viewmodel.ConverterViewModel
import kotlinx.coroutines.launch

class Converter : Fragment() {

    private var _binding: FragmentConverterBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ConverterViewModel by viewModels {
        val repo = ConverterRepository(requireActivity().applicationContext, RetrofitClient.api)
        ConverterViewModel.ConverterVmFactory(requireActivity().application, repo)
    }

    // --------- Reklam objeleri + ID'ler ---------

    private var interstitialAd: InterstitialAd? = null

    // Geçiş reklamı (TEST ID)
    private val INTERSTITIAL_AD_UNIT_ID_TEST =
        "ca-app-pub-3940256099942544/1033173712"

    // Senin gerçek geçiş reklamı ID'n
    private val INTERSTITIAL_AD_UNIT_ID_REAL =
        "ca-app-pub-4989319681659340/9900536478"

    // ŞU AN HANGİSİNİ KULLANACAĞIMIZI BURADAN SEÇİYORUZ:
    private val INTERSTITIAL_AD_UNIT_ID = INTERSTITIAL_AD_UNIT_ID_TEST
    // private val INTERSTITIAL_AD_UNIT_ID = INTERSTITIAL_AD_UNIT_ID_REAL

    // --------- Dosya seçici ---------

    private val pickFileLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) {
                toast("Dosya seçilmedi")
                return@registerForActivityResult
            }
            viewModel.onFilePicked(uri)
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentConverterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // AdMob init
        MobileAds.initialize(requireContext()) {}

        // Banner yükle
        val adRequest = AdRequest.Builder().build()
        binding.bannerAdView.loadAd(adRequest)
        binding.bannerAdView2.loadAd(adRequest)

        // Geçiş reklamını yükle
        loadInterstitialAd()

        // İlk spinner
        setupSpinner(listOf("pdf"))

        binding.spinnerFormat.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>, v: View?, position: Int, id: Long) {
                    viewModel.setTarget(parent.getItemAtPosition(position).toString())
                }
                override fun onNothingSelected(parent: AdapterView<*>) {}
            }

        binding.sec.setOnClickListener { pickFileLauncher.launch(arrayOf("*/*")) }

        // Kredi kontrolü (reklam izleyip kredi kazanma YOK)
        binding.cevir.setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            val prefs = ctx.getSharedPreferences("auth_prefs", Context.MODE_PRIVATE)
            val credits = prefs.getInt("credits", -1)

            if (credits > 0 || credits == -1) {
                // Kredi varsa veya sistem -1 özel durumu ise normal çevir
                viewModel.convert()
            } else {
                // Kredi yok → sadece uyarı ver
                toast("Kredin bitti! Yeni kredi almak için giriş yapman veya paket alman gerekiyor.")
            }
        }

        showCreditsOnUi()
        observeState()
        render(ConvertUiState.Idle)
    }

    // --------- ViewModel state ---------

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.state.collect { render(it) }
        }
    }

    private fun render(state: ConvertUiState) {
        when (state) {
            is ConvertUiState.Idle -> setBusy(false)

            is ConvertUiState.FileSelected -> {
                binding.textView.text = state.fileName
                setupSpinner(state.targets)
                setBusy(false)
            }

            is ConvertUiState.Loading -> setBusy(true)

            is ConvertUiState.Success -> {
                setBusy(false)

                // Krediyi azalt
                val prefs = requireContext().getSharedPreferences("auth_prefs", Context.MODE_PRIVATE)
                val cur = prefs.getInt("credits", -1)
                if (cur > 0) {
                    prefs.edit().putInt("credits", cur - 1).apply()
                }
                showCreditsOnUi()

                showSuccessDialog(state.savedUri, state.outName)

                // Dönüştürme başarılı → geçiş reklamı
                showInterstitialAd()
            }

            is ConvertUiState.Error -> {
                setBusy(false)
                toast(state.message)
            }
        }
    }

    // --------- UI yardımcıları ---------

    private fun setupSpinner(items: List<String>) {
        val ctx = context ?: return
        val adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, items)
        binding.spinnerFormat.adapter = adapter
    }

    private fun setBusy(busy: Boolean) {
        binding.cevir.isEnabled = !busy
        binding.cevir.text = if (busy) "Çevriliyor..." else "Dönüştür"

        binding.root.findViewById<ProgressBar?>(R.id.progressBar3)?.apply {
            isIndeterminate = true
            visibility = if (busy) View.VISIBLE else View.GONE
        }

        binding.spinnerFormat.isEnabled = !busy
        binding.sec.isEnabled = !busy
    }

    private fun toast(msg: String) {
        val ctx = context ?: return
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    }

    private fun showSuccessDialog(uri: Uri, outName: String) {
        val ctx = context ?: return
        val locationText = getDownloadsLocationText(uri, outName)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("Dönüştürme tamamlandı ✅")
            .setMessage("Kaydedildi: $outName\n\n$locationText")
            .setPositiveButton("Aç") { _, _ -> openFile(uri, outName) }
            .setNeutralButton("Paylaş") { _, _ -> shareFile(uri) }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun openFile(uri: Uri, outName: String) {
        val ctx = context ?: return
        val mime = mimeFromName(outName)

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        if (intent.resolveActivity(ctx.packageManager) != null) {
            startActivity(intent)
        } else {
            toast("Bu dosya türünü açacak uygulama yok.\nKonum: Downloads/$outName")
        }
    }

    private fun shareFile(uri: Uri) {
        val ctx = context ?: return
        val mime = ctx.contentResolver.getType(uri) ?: "*/*"

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        startActivity(Intent.createChooser(intent, "Dosyayı paylaş"))
    }

    private fun getDownloadsLocationText(uri: Uri, fallbackName: String): String {
        val ctx = context ?: return "Konum: Downloads/$fallbackName"
        val resolver = ctx.contentResolver

        val projection = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH
        )

        resolver.query(uri, projection, null, null, null)?.use { c ->
            val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val pathIdx = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)

            if (c.moveToFirst()) {
                val name = if (nameIdx >= 0) c.getString(nameIdx) else fallbackName
                val relPath = if (pathIdx >= 0) c.getString(pathIdx) else Environment.DIRECTORY_DOWNLOADS + "/"
                return "Konum: $relPath$name"
            }
        }

        return "Konum: Downloads/$fallbackName"
    }

    private fun mimeFromName(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "ppt" -> "application/vnd.ms-powerpoint"
            "doc" -> "application/msword"
            else -> "*/*"
        }
    }

    private fun showCreditsOnUi() {
        val ctx = context ?: return
        val prefs = ctx.getSharedPreferences("auth_prefs", Context.MODE_PRIVATE)
        val credits = prefs.getInt("credits", -1)

        binding.textCredit.text = if (credits >= 0) {
            "Kalan kredi: $credits"
        } else {
            "Kredi bilgisi yok"
        }
    }

    // --------- GEÇİŞ (INTERSTITIAL) REKLAM ---------

    private fun loadInterstitialAd() {
        val request = AdRequest.Builder().build()
        InterstitialAd.load(
            requireContext(),
            INTERSTITIAL_AD_UNIT_ID,
            request,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    interstitialAd = null
                }
            }
        )
    }

    private fun showInterstitialAd() {
        val ad = interstitialAd
        if (ad != null) {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    interstitialAd = null
                    loadInterstitialAd()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    interstitialAd = null
                    loadInterstitialAd()
                }

                override fun onAdShowedFullScreenContent() {
                    interstitialAd = null
                }
            }
            ad.show(requireActivity())
        } else {
            // Hazır değilse sessizce yeniden yükle
            loadInterstitialAd()
        }
    }


    override fun onResume() {
        super.onResume()
        showCreditsOnUi()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
