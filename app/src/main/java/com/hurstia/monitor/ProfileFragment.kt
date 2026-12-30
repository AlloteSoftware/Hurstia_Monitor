package com.hurstia.monitor

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.hurstia.monitor.databinding.FragmentProfileBinding
import com.hurstia.monitor.databinding.ItemInfoBinding
import com.hurstia.monitor.databinding.ItemRowBinding
import com.hurstia.monitor.databinding.ItemSwitchBinding

/** «Профиль»: токен с сайта или, если устройство подключено, аккаунт; уведомления, язык, о приложении. */
class ProfileFragment : Fragment() {
    private val vm: MainViewModel by activityViewModels()
    private var bind: (() -> Unit)? = null      // обновить переключатели; null, пока вкладки нет на экране
    private val askNotices = registerForActivityResult(ActivityResultContracts.RequestPermission()) { bind?.invoke() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val b = FragmentProfileBinding.inflate(inflater, container, false)
        Fmt.sidePad(b.page)

        Fmt.press(b.btnConnect)
        b.btnConnect.foreground = Fmt.raisedFg(requireContext(), 12f)
        b.btnConnect.setOnClickListener { connect(b) }
        b.etToken.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) connect(b)
            false
        }
        Account.state.observe(viewLifecycleOwner) { account(b, it) }
        vm.connect.observe(viewLifecycleOwner) { s ->
            b.btnConnect.isEnabled = !s.busy
            b.btnConnect.alpha = if (s.busy) 0.5f else 1f
            b.tvConnectError.text = if (s.busy) getString(R.string.connecting) else s.error?.let { Ui.error(requireContext(), it) }
            b.tvConnectError.visibility = if (s.busy || s.error != null) View.VISIBLE else View.GONE
        }

        notices(b)
        row(b.rowLanguage, R.string.row_language, Lang.label(requireContext())) { Lang.choose(requireContext()) }
        row(b.rowTerms, R.string.row_terms, "") { Terms.show(requireContext()) }
        row(b.rowAbout, R.string.row_about, BuildConfig.VERSION_NAME) {
            Fmt.info(requireContext(), R.string.app_name, listOf(
                getString(R.string.about_version, BuildConfig.VERSION_NAME),
                getString(R.string.about_site),
                getString(R.string.about_copyright),
            ).joinToString("\n"))
        }
        if (BuildConfig.DEBUG) test(b)
        return b.root
    }

    /** Проверка режима без аккаунта, чтобы не ждать сутки. В версии для людей строки нет, поэтому текст не в переводах. */
    private fun test(b: FragmentProfileBinding) {
        b.boxTest.visibility = View.VISIBLE
        row(b.rowTest, R.string.test_reset, "") {
            Mine.release(requireContext())
            Account.forgetGuestLeft()
            Toast.makeText(requireContext(), R.string.test_done, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isHidden) vm.refreshAccount()       // вкладка создаётся заранее; при показе обновит onHiddenChanged
        bind?.invoke()          // вернулись из настроек телефона
    }

    override fun onDestroyView() {
        super.onDestroyView()
        bind = null
    }

    private fun notices(b: FragmentProfileBinding) {
        val ctx = requireContext()
        val rows = Notice.entries.map { n ->
            ItemSwitchBinding.inflate(layoutInflater, b.boxNotices, true).also { r ->
                r.tvSwitch.setText(n.title)
                r.tvSwitchText.setText(n.text)
                r.root.setOnClickListener {
                    val on = !r.swOn.isChecked
                    Notices.set(ctx, n, on)
                    // запретили раньше — Android молча откажет, и останется строка со ссылкой на настройки
                    if (on && !Notices.allowed(ctx, n) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                        askNotices.launch(Manifest.permission.POST_NOTIFICATIONS)
                    bind?.invoke()
                }
                if (BuildConfig.DEBUG) r.root.setOnLongClickListener { Notices.rehearse(ctx); true }
            }
        }
        b.tvNoticesOff.setOnClickListener { startActivity(Notices.settings(ctx)) }
        bind = {
            Notice.entries.forEachIndexed { i, n -> rows[i].swOn.isChecked = Notices.wanted(ctx, n) && Notices.allowed(ctx, n) }
            val off = Notice.entries.any { Notices.wanted(ctx, it) && !Notices.allowed(ctx, it) }
            b.tvNoticesOff.visibility = if (off) View.VISIBLE else View.GONE
        }
        bind?.invoke()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) vm.refreshAccount()
    }

    private fun connect(b: FragmentProfileBinding) {
        Ui.hideKeyboard(requireActivity())
        vm.connect(b.etToken.text.toString())
    }

    private fun account(b: FragmentProfileBinding, s: AccountState) {
        b.boxToken.visibility = if (s.bound) View.GONE else View.VISIBLE
        b.boxAccount.visibility = if (s.bound) View.VISIBLE else View.GONE
        if (!s.bound) return
        b.etToken.text.clear()          // одноразовый, больше не нужен
        val dash = getString(R.string.dash)
        val me = s.me
        info(b.infoEmail, R.string.acc_email, me?.email ?: dash)
        info(b.infoTier, R.string.acc_tier, me?.let { tier(it.tier) } ?: dash)
        info(b.infoDevice, R.string.acc_device, me?.device ?: dash)
        info(b.infoLeft, R.string.acc_left, if (me == null) dash else getString(R.string.acc_left_of, me.aboutLeft, me.aboutDay))
    }

    private fun tier(code: String): String = when (code) {
        "5" -> getString(R.string.tier_5)
        "10" -> getString(R.string.tier_10)
        else -> code.replaceFirstChar { it.uppercase() }
    }

    private fun info(r: ItemInfoBinding, name: Int, value: String) {
        r.tvInfoName.setText(name)
        r.tvInfoValue.text = value
    }

    private fun row(r: ItemRowBinding, name: Int, value: String, click: () -> Unit) {
        r.tvName.setText(name)
        r.tvRowValue.text = value
        r.root.setOnClickListener { click() }
    }
}
