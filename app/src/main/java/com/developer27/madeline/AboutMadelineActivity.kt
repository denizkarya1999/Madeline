package com.developer27.madeline

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.developer27.madeline.databinding.ActivityAboutMadelineBinding

class AboutMadelineActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAboutMadelineBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAboutMadelineBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // The version shown is the one this build was installed with.
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName
        binding.textViewVersion.text = getString(R.string.about_version, versionName)

        // When the website is clicked, open the URL in a browser.
        binding.textViewWebsite.setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.website_url)))
            try {
                startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.no_browser, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
