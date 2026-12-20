package com.togg.trux.systemui

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class TruXSystemUIActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(TextView(this).apply {
            text = "TruX SystemUI"
            textSize = 24f
            setPadding(48, 48, 48, 48)
        })
    }
}
