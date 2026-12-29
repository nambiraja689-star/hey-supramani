package com.example.device

import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Local-only guard that blocks Accessibility automation on banking, payment,
 * wallet, password manager, authenticator, OTP, and lock-screen apps/fields.
 * Never transmits or logs any package names or screen content.
 */
object SensitiveScreenGuard {

    private val blockedExactPackages = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "in.org.npci.upiapp",                     // BHIM UPI
        "com.dreamplug.androidapp",               // CRED
        "com.paypal.android.p2pmobile",           // PayPal
        "com.google.android.apps.walletnfcrel",   // Google Wallet
        "com.samsung.android.spay",               // Samsung Pay / Wallet
        "com.samsung.android.authfw",             // Samsung Pass
        "com.google.android.apps.authenticator2", // Google Authenticator
        "com.azure.authenticator",                // Microsoft Authenticator
        "com.authy.authy",                        // Authy
        "com.android.systemui",                   // Lock screen / PIN pad / system dialogs
        "com.android.settings",                   // Security / credential settings
        "com.sbi.lotusintouch",                   // YONO SBI
        "com.snapwork.hdfc",                      // HDFC MobileBanking
        "com.csam.icici.bank.imobile",            // ICICI iMobile
        "com.axis.mobile",                        // Axis Mobile
        "com.msf.kbank.mobile",                   // Kotak 811
    )

    private val blockedPackageKeywords = listOf(
        "bank",
        "upi",
        "paytm",
        "phonepe",
        "gpay",
        "wallet",
        "payment",
        "banking",
        "bhim",
        "yono",
        "hdfc",
        "icici",
        "axisbank",
        "kotak",
        "netbank",
        "razorpay",
        "stripe",
        "paypal",
        "authenticator",
        "password",
        "bitwarden",
        "1password",
        "lastpass",
        "keepass",
        "keyguard",
        "otp",
    )

    fun isBlockedPackage(rawPackageName: String?): Boolean {
        val pkg = rawPackageName?.trim()?.lowercase().orEmpty()
        if (pkg.isEmpty()) return false
        if (pkg in blockedExactPackages) return true
        // Split package segments and avoid blocking Hey Supramani itself.
        if (pkg.startsWith("com.aistudio.heysupramani")) return false
        return blockedPackageKeywords.any { keyword -> pkg.contains(keyword) }
    }

    fun isSensitivePasswordField(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return true
        val inputClass = node.inputType and InputType.TYPE_MASK_CLASS
        val variation = node.inputType and InputType.TYPE_MASK_VARIATION
        return when (inputClass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    /**
     * Checks locally whether the active window contains any password/PIN input field
     * (without reading or logging text values). Bounded traversal to stay fast.
     */
    fun windowContainsPasswordField(root: AccessibilityNodeInfo?, maxNodes: Int = 120): Boolean {
        if (root == null) return false
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val node = queue.removeFirst()
            visited++
            if (isSensitivePasswordField(node)) return true
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }
}
