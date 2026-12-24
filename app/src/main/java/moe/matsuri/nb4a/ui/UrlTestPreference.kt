package moe.matsuri.nb4a.ui

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import androidx.core.content.res.TypedArrayUtils
import androidx.core.view.isVisible
import androidx.preference.EditTextPreference
import com.google.android.material.switchmaterial.SwitchMaterial
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.ui.normalizeUrlTestRetryConcurrent
import io.nekohasekai.sagernet.ui.normalizeUrlTestRetryFailPercent
import io.nekohasekai.sagernet.ui.normalizeUrlTestRetryMaxCount

class UrlTestPreference
@JvmOverloads
constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = TypedArrayUtils.getAttr(
        context, R.attr.editTextPreferenceStyle,
        android.R.attr.editTextPreferenceStyle
    ),
    defStyleRes: Int = 0
) : EditTextPreference(context, attrs, defStyleAttr, defStyleRes) {

    var concurrent: EditText? = null
    var timeout: EditText? = null
    var retryEnabledSwitch: SwitchMaterial? = null
    var retryFieldsLayout: View? = null
    var retryConcurrent: EditText? = null
    var retryMaxCount: EditText? = null
    var retryFailPercent: EditText? = null

    init {
        dialogLayoutResource = R.layout.layout_urltest_preference_dialog

        setOnBindEditTextListener {
            concurrent = it.rootView.findViewById(R.id.edit_concurrent)
            concurrent?.apply {
                setText(DataStore.connectionTestConcurrent.toString())
            }
            timeout = it.rootView.findViewById(R.id.edit_timeout)
            timeout?.apply {
                setText(DataStore.connectionTestTimeout.toString())
            }
            it.rootView.findViewById<LinearLayout>(R.id.concurrent_layout)?.isVisible = true
            it.rootView.findViewById<LinearLayout>(R.id.timeout_layout)?.isVisible = true

            it.rootView.findViewById<LinearLayout>(R.id.retry_layout)?.isVisible = true
            retryFieldsLayout = it.rootView.findViewById(R.id.retry_fields_layout)
            retryConcurrent = it.rootView.findViewById<EditText>(R.id.edit_retry_concurrent)?.apply {
                setText(DataStore.connectionTestRetryConcurrent.toString())
            }
            retryMaxCount = it.rootView.findViewById<EditText>(R.id.edit_retry_max_count)?.apply {
                setText(DataStore.connectionTestRetryMaxCount.toString())
            }
            retryFailPercent = it.rootView.findViewById<EditText>(R.id.edit_retry_fail_percent)?.apply {
                setText(DataStore.connectionTestRetryFailPercent.toString())
            }
            retryEnabledSwitch = it.rootView.findViewById<SwitchMaterial>(R.id.switch_retry_enabled)?.apply {
                isChecked = DataStore.connectionTestRetryEnabled
                setOnCheckedChangeListener { _, checked -> setRetryFieldsEnabled(checked) }
            }
            setRetryFieldsEnabled(DataStore.connectionTestRetryEnabled)
        }

        setOnPreferenceChangeListener { _, _ ->
            concurrent?.apply {
                var newConcurrent = text?.toString()?.toIntOrNull()
                if (newConcurrent == null || newConcurrent <= 0) {
                    newConcurrent = 5
                }
                DataStore.connectionTestConcurrent = newConcurrent
            }
            timeout?.apply {
                var newTimeout = text?.toString()?.toIntOrNull()
                if (newTimeout == null || newTimeout <= 0) {
                    newTimeout = 3000
                }
                DataStore.connectionTestTimeout = newTimeout
            }
            retryEnabledSwitch?.let {
                DataStore.connectionTestRetryEnabled = it.isChecked
            }
            DataStore.connectionTestRetryConcurrent =
                normalizeUrlTestRetryConcurrent(retryConcurrent?.text?.toString()?.toIntOrNull())
            DataStore.connectionTestRetryMaxCount =
                normalizeUrlTestRetryMaxCount(retryMaxCount?.text?.toString()?.toIntOrNull())
            DataStore.connectionTestRetryFailPercent =
                normalizeUrlTestRetryFailPercent(retryFailPercent?.text?.toString()?.toIntOrNull())
            true
        }
    }

    private fun setRetryFieldsEnabled(enabled: Boolean) {
        retryFieldsLayout?.alpha = if (enabled) 1f else 0.38f
        retryConcurrent?.isEnabled = enabled
        retryMaxCount?.isEnabled = enabled
        retryFailPercent?.isEnabled = enabled
    }

}
