package com.cosmos.unreddit.ui.common

import android.content.DialogInterface
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.cosmos.unreddit.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

fun Fragment.showLoginRequiredDialog(
    isLoggedIn: Boolean,
    onAcknowledge: (DialogInterface) -> Unit = { dialog: DialogInterface -> dialog.dismiss() },
) {
    @StringRes val body: Int =
        if (isLoggedIn) R.string.dialog_login_required_account_body else R.string.dialog_login_required_body
    MaterialAlertDialogBuilder(requireContext())
        .setTitle(R.string.dialog_login_required_title)
        .setMessage(body)
        .setPositiveButton(R.string.dialog_ok) { dialog: DialogInterface, _: Int -> onAcknowledge(dialog) }
        .setCancelable(false)
        .show()
}
