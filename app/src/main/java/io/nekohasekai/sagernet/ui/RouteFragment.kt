package io.nekohasekai.sagernet.ui

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.*
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.database.RuleEntity
import io.nekohasekai.sagernet.database.SagerDatabase
import io.nekohasekai.sagernet.databinding.LayoutEmptyRouteBinding
import io.nekohasekai.sagernet.databinding.LayoutRouteItemBinding
import io.nekohasekai.sagernet.ktx.*
import io.nekohasekai.sagernet.route.RouteNodeHealth
import io.nekohasekai.sagernet.route.RouteNodeState
import io.nekohasekai.sagernet.route.routeNodeAlertSignature
import io.nekohasekai.sagernet.route.routeNodeEditRetestIds
import io.nekohasekai.sagernet.widget.ListListener
import io.nekohasekai.sagernet.widget.UndoSnackbarManager

internal fun reorderRuleItems(ruleList: MutableList<RuleEntity>, from: Int, to: Int): List<RuleEntity> {
    if (from == to || from <= 0 || to <= 0) return emptyList()
    val fromIdx = from - 1
    val toIdx = to - 1
    if (fromIdx !in ruleList.indices || toIdx !in ruleList.indices) return emptyList()

    val first = ruleList[fromIdx]
    var previousOrder = first.userOrder
    val (step, range) = if (from < to) Pair(1, fromIdx until toIdx) else Pair(-1, fromIdx downTo to)
    val changed = ArrayList<RuleEntity>(kotlin.math.abs(to - from) + 1)
    for (i in range) {
        val next = ruleList[i + step]
        val order = next.userOrder
        next.userOrder = previousOrder
        previousOrder = order
        ruleList[i] = next
        changed.add(next)
    }
    first.userOrder = previousOrder
    ruleList[toIdx] = first
    changed.add(first)
    return changed
}

class RouteFragment : ToolbarFragment(R.layout.layout_route), Toolbar.OnMenuItemClickListener {

    companion object {
        val CN_APPS = setOf(
            "com.tencent.mm",
            "com.tencent.mobileqq",
            "com.eg.android.AlipayGphone",
            "com.taobao.taobao",
            "com.jingdong.app.mall",
            "tv.danmaku.bili",
            "com.ss.android.ugc.aweme",
            "com.netease.cloudmusic",
            "com.autonavi.minimap",
            "com.baidu.BaiduMap",
            "com.xunmeng.pinduoduo",
            "com.sankuai.meituan",
            "com.zhihu.android",
            "com.sina.weibo",
            "com.coolapk.market",
        )

        val FOREIGN_APPS = setOf(
            "org.telegram.messenger",
            "org.thunderdog.challegram",
            "com.google.android.youtube",
            "com.twitter.android",
            "com.android.chrome",
            "com.google.android.gms",
            "com.android.vending",
            "com.discord",
            "com.whatsapp",
            "com.instagram.android",
            "com.zhiliaoapp.musically",
            "com.openai.chatgpt",
            "com.netflix.mediaclient",
            "com.spotify.music",
        )
    }

    lateinit var activity: MainActivity
    lateinit var ruleListView: RecyclerView
    lateinit var ruleAdapter: RuleAdapter
    lateinit var undoManager: UndoSnackbarManager<RuleEntity>
    private var modeBanner: View? = null
    private var modeBannerText: android.widget.TextView? = null
    private var modeBannerAction: View? = null
    private var healthBanner: View? = null
    private var healthBannerText: TextView? = null
    private var healthBannerRows: LinearLayout? = null
    private var healthRowsSignature: String? = null
    private var lastAlertSignature: String? = null

    // 从失败详情里点规则去改：回来只重测这条规则改后需要重测的那一个节点
    private var editingRuleId = 0L
    private var editingOutboundBefore = 0L
    // 刚改完一条规则返回：顶部告警条已列出剩下的未改失败规则，这一轮不再弹模态框
    // 打断用户继续点下一条
    private var suppressHealthDialogOnce = false
    private val ruleEditLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val ruleId = editingRuleId
        val beforeOutbound = editingOutboundBefore
        editingRuleId = 0L
        editingOutboundBefore = 0L
        if (ruleId <= 0L) return@registerForActivityResult
        // 没保存就退出：不重测
        if (result.resultCode != android.app.Activity.RESULT_OK) return@registerForActivityResult
        val appContext = context?.applicationContext ?: return@registerForActivityResult
        // 规则改过了：算新的一轮，改完仍失败可以再提醒一次
        RouteNodeHealth.clearAlerted()
        lastAlertSignature = null
        suppressHealthDialogOnce = true
        updateHealthBanner()
        runOnDefaultDispatcher {
            val rule = runCatching { SagerDatabase.rulesDao.getById(ruleId) }.getOrNull()
            val newOutbound = rule?.outbound ?: 0L
            // 补丁 35：只测新节点或原本就失败的那个节点。改前的旧节点一律不重测——它的
            // 结论原样保留，仍指向它的其他规则在告警条里继续稳定显示，可以逐条改完。
            val affected = routeNodeEditRetestIds(
                beforeOutbound = beforeOutbound,
                newOutbound = newOutbound,
                previouslyNotAvailable =
                    RouteNodeHealth.resultOf(newOutbound)?.state != RouteNodeState.AVAILABLE,
            )
            if (affected.isEmpty()) {
                onMainDispatcher { suppressHealthDialogOnce = false }
                return@runOnDefaultDispatcher
            }
            // 只重测这一个节点；其他节点（包括旧节点）的结果不动
            RouteNodeHealth.check(
                context = appContext,
                force = true,
                onlyProfileIds = affected,
            )
        }
    }

    private val healthListener = object : RouteNodeHealth.Listener {
        override fun onRouteNodeHealthChanged() {
            val root = view ?: return
            root.post {
                if (!isAdded) return@post
                updateHealthBanner()
                if (::ruleAdapter.isInitialized) {
                    ruleAdapter.notifyItemRangeChanged(1, ruleAdapter.ruleList.size)
                }
                maybeShowHealthDialog()
            }
        }
    }

    fun autoReloadServiceIfStarted() {
        if (DataStore.serviceState.started) {
            runOnDefaultDispatcher {
                try {
                    SagerNet.reloadService()
                } catch (e: Exception) {
                    Logs.w(e)
                }
            }
        }
    }

    private fun updateModeBanner() {
        val banner = modeBanner ?: return
        val text = modeBannerText ?: return
        when {
            DataStore.globalMode -> {
                banner.visibility = View.VISIBLE
                text.setText(R.string.route_banner_global_mode)
            }
            DataStore.smartMode -> {
                banner.visibility = View.VISIBLE
                text.setText(R.string.route_banner_smart_mode)
            }
            else -> {
                banner.visibility = View.GONE
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateModeBanner()
        updateHealthMenu()
        updateHealthBanner()
        // 回到路由页/回到前台：先把上次记住的结果放回列表和告警条。
        // 不因为回到前台就重测，也不对已经提醒过的失败重复打扰；
        // 只有换了网络、或新增/改过规则导致完全没结果的节点才补测。
        RouteNodeHealth.restore(context = context?.applicationContext)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        activity = requireActivity() as MainActivity

        ViewCompat.setOnApplyWindowInsetsListener(view, ListListener)
        toolbar.setTitle(R.string.menu_route)
        toolbar.inflateMenu(R.menu.add_route_menu)
        toolbar.setOnMenuItemClickListener(this)

        modeBanner = view.findViewById(R.id.route_mode_banner)
        modeBannerText = view.findViewById(R.id.route_mode_banner_text)
        modeBannerAction = view.findViewById(R.id.route_mode_banner_action)
        modeBannerAction?.setOnClickListener {
            DataStore.smartMode = false
            DataStore.globalMode = false
            activity.refreshProxyModeCard()
            updateModeBanner()
            autoReloadServiceIfStarted()
        }
        updateModeBanner()

        healthBanner = view.findViewById(R.id.route_health_banner)
        healthBannerText = view.findViewById(R.id.route_health_banner_text)
        healthBannerRows = view.findViewById(R.id.route_health_banner_rows)
        RouteNodeHealth.addListener(healthListener)
        updateHealthMenu()
        updateHealthBanner()

        ruleListView = view.findViewById(R.id.route_list)
        updateBottomPadding()
        ruleListView.layoutManager = FixedLinearLayoutManager(ruleListView)
        ruleAdapter = RuleAdapter()
        ProfileManager.addListener(ruleAdapter)
        ruleListView.adapter = ruleAdapter
        io.nekohasekai.sagernet.ui.motion.SmoothMotion.run {
            ruleListView.attachSmoothOverscroll()
        }
        undoManager = UndoSnackbarManager(activity, ruleAdapter)

        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, ItemTouchHelper.START) {

            override fun getSwipeDirs(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
            ) = if (viewHolder is RuleAdapter.DocumentHolder) {
                0
            } else {
                super.getSwipeDirs(recyclerView, viewHolder)
            }

            override fun getDragDirs(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
            ) = if (viewHolder is RuleAdapter.DocumentHolder) {
                0
            } else {
                super.getDragDirs(recyclerView, viewHolder)
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val index = viewHolder.bindingAdapterPosition
                ruleAdapter.remove(index)
                undoManager.remove(index to (viewHolder as RuleAdapter.RuleHolder).rule)
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder,
            ): Boolean {
                return if (target is RuleAdapter.DocumentHolder) {
                    false
                } else {
                    ruleAdapter.move(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)
                    true
                }
            }

            override fun clearView(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
            ) {
                super.clearView(recyclerView, viewHolder)
                ruleAdapter.commitMove()
            }
        }).attachToRecyclerView(ruleListView)
    }

    fun updateBottomPadding() {
        if (!::ruleListView.isInitialized) return
        ruleListView.clipToPadding = false
        ruleListView.updatePadding(bottom = dp2px(if (DataStore.showBottomBar) 80 else 4))
    }

    override fun onDestroy() {
        RouteNodeHealth.removeListener(healthListener)
        if (::ruleAdapter.isInitialized) {
            ProfileManager.removeListener(ruleAdapter)
        }
        super.onDestroy()
    }

    private fun currentFailingRules(): List<RuleEntity> {
        if (!::ruleAdapter.isInitialized) return emptyList()
        return RouteNodeHealth.currentFailures(ruleAdapter.ruleList)
    }

    /**
     * 顶部告警条：探测中显示进度；有失败节点时，每个失败规则占一行、自己可点，
     * 点哪一行就直接进哪条规则的编辑页（不再经过中间对话框）。
     */
    private fun updateHealthBanner() {
        val banner = healthBanner ?: return
        val text = healthBannerText ?: return
        val rows = healthBannerRows ?: return
        val ctx = context ?: return
        if (!RouteNodeHealth.isEnabled()) {
            banner.visibility = View.GONE
            clearHealthRows(rows)
            return
        }
        if (RouteNodeHealth.checking) {
            banner.visibility = View.VISIBLE
            text.setTextColor(ContextCompat.getColor(ctx, R.color.color_route_config))
            val failing = currentFailingRules()
            if (failing.isEmpty()) {
                text.setText(R.string.route_node_checking)
                clearHealthRows(rows)
                return
            }
            // 补丁 35：探测中也不清掉还没改的失败规则行。改完一条返回后，剩下几条照样
            // 逐行显示、可以接着点下一条改，不必干等这一轮探测结束。
            text.setText(R.string.route_node_checking_keep_rows)
            bindHealthRows(rows, failing)
            return
        }
        val failing = currentFailingRules()
        if (failing.isEmpty()) {
            banner.visibility = View.GONE
            clearHealthRows(rows)
            return
        }
        banner.visibility = View.VISIBLE
        text.setTextColor(ContextCompat.getColor(ctx, R.color.color_route_block))
        text.setText(R.string.route_node_failed_banner)
        bindHealthRows(rows, failing)
    }

    private fun clearHealthRows(rows: LinearLayout) {
        healthRowsSignature = null
        if (rows.childCount > 0) rows.removeAllViews()
    }

    /** 失败规则列表：同一批失败不重复重建，避免探测过程中告警条闪动。 */
    private fun bindHealthRows(rows: LinearLayout, failing: List<RuleEntity>) {
        // 规则 id + 出站 + 名字：改指向别的节点或改名字时也要重画行文字
        val signature = failing.joinToString(",") {
            it.id.toString() + ":" + it.outbound + ":" + it.displayName()
        }
        if (signature == healthRowsSignature && rows.childCount == failing.size) return
        healthRowsSignature = signature
        rows.removeAllViews()
        for (rule in failing) {
            val row = layoutInflater.inflate(R.layout.route_health_banner_row, rows, false)
            val label = row.findViewById<TextView>(R.id.route_health_row_text)
            label.text = "• " + rule.displayName() + " → " +
                    getString(R.string.route_node_failed_suffix, rule.displayOutbound())
            row.setOnClickListener { openRuleEditor(rule) }
            rows.addView(row)
        }
    }

    /**
     * 同一批失败只弹一次详情；已经提醒过（上次弹过、或顶部已经闪现过）的不再重复提醒。
     * 手动测试、改过规则、或换了网络/重连 VPN 后才会重新允许提醒。
     */
    private fun maybeShowHealthDialog() {
        if (!RouteNodeHealth.isEnabled()) return
        if (RouteNodeHealth.checking) return
        val failing = currentFailingRules()
        if (failing.isEmpty()) {
            lastAlertSignature = null
            return
        }
        val signature = routeNodeAlertSignature(failing)
        if (suppressHealthDialogOnce) {
            // 刚改完一条规则返回：告警条已经在列剩下的未改失败规则，别再弹模态框打断
            suppressHealthDialogOnce = false
            lastAlertSignature = signature
            RouteNodeHealth.markAlerted(signature)
            return
        }
        if (signature == lastAlertSignature) return
        lastAlertSignature = signature
        if (signature == RouteNodeHealth.alertedSignature()) return
        RouteNodeHealth.markAlerted(signature)
        showHealthDialog(failing)
    }

    /** 失败详情：每条规则可直接点进去修改，改完回来只重测它涉及的节点。 */
    private fun showHealthDialog(failing: List<RuleEntity> = currentFailingRules()) {
        if (failing.isEmpty() || !isAdded) return
        val items = failing.map { rule ->
            getString(
                R.string.route_node_failed_item,
                rule.displayName(),
                rule.displayOutbound(),
            )
        }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.route_node_failed_dialog_title)
            .setMessage(R.string.route_node_failed_dialog_hint)
            .setItems(items) { _, which ->
                failing.getOrNull(which)?.let { openRuleEditor(it) }
            }
            .setPositiveButton(R.string.route_node_check_again) { _, _ ->
                RouteNodeHealth.check(context = context?.applicationContext, force = true)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** 进编辑页并记住这条规则原来的出站，回来时只测改前/改后的节点。 */
    private fun openRuleEditor(rule: RuleEntity) {
        editingRuleId = rule.id
        editingOutboundBefore = rule.outbound
        ruleEditLauncher.launch(
            Intent(requireContext(), RouteSettingsActivity::class.java).apply {
                putExtra(RouteSettingsActivity.EXTRA_ROUTE_ID, rule.id)
            }
        )
    }

    /** 总开关在 ⋮ 菜单里：菜单项的勾选状态跟随真实设置。 */
    private fun updateHealthMenu() {
        toolbar.menu.findItem(R.id.action_route_node_health)?.isChecked = RouteNodeHealth.isEnabled()
    }

    private fun applyHealthEnabled(enabled: Boolean) {
        DataStore.routeNodeHealthEnabled = enabled
        updateHealthMenu()
        // 菜单项是 checkable 的：点完再校一次勾选，避免框架自己又翻回去
        toolbar.post { updateHealthMenu() }
        val appContext = context?.applicationContext
        if (!enabled) {
            RouteNodeHealth.reset()
            RouteNodeHealth.cancelNotification(appContext)
            hideHealthUi()
            snackbar(R.string.route_node_health_turned_off).show()
        } else {
            snackbar(R.string.route_node_health_turned_on).show()
            RouteNodeHealth.check(context = appContext)
        }
    }

    private fun hideHealthUi() {
        healthBanner?.visibility = View.GONE
        healthBannerRows?.let { clearHealthRows(it) }
        lastAlertSignature = null
        if (::ruleAdapter.isInitialized) {
            ruleAdapter.notifyItemRangeChanged(1, ruleAdapter.ruleList.size)
        }
    }

    /** ⚡ 手动测一遍启用中单节点路由出站的连通性：强制重新探测，结果立刻回到列表和告警条。 */
    private fun manualRouteNodeCheck() {
        if (!RouteNodeHealth.isEnabled()) {
            snackbar(R.string.route_node_health_off_hint).show()
            return
        }
        if (RouteNodeHealth.checking) return
        // 手动测试算新的一轮：已经提醒过的同一批失败也可以再提醒一次
        lastAlertSignature = null
        RouteNodeHealth.clearAlerted(includeNotify = false)
        snackbar(R.string.route_node_checking).show()
        RouteNodeHealth.check(context = context?.applicationContext, force = true)
    }

    override fun onMenuItemClick(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_new_route -> {
                startActivity(Intent(context, RouteSettingsActivity::class.java))
            }
            R.id.action_check_route_nodes -> {
                manualRouteNodeCheck()
            }
            R.id.action_route_node_health -> {
                // 菜单项是 checkable 的：以真实设置为准，显式切换
                val enabled = !RouteNodeHealth.isEnabled()
                item.isChecked = enabled
                applyHealthEnabled(enabled)
            }
            R.id.action_update_rule_sets -> {
                android.widget.Toast.makeText(
                    requireContext(),
                    R.string.route_rule_sets_running,
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                runOnDefaultDispatcher {
                    val catalogErr = io.nekohasekai.sagernet.route.RuleSetCatalog.refreshCatalog()
                    val (updated, errors) = io.nekohasekai.sagernet.route.RuleSetCatalog.refreshUsedRuleSets()
                    val catalogSize = io.nekohasekai.sagernet.route.RuleSetCatalog.current().size
                    autoReloadServiceIfStarted()
                    onMainDispatcher {
                        if (!isAdded) return@onMainDispatcher
                        if (errors.isEmpty() && catalogErr == null) {
                            snackbar(getString(R.string.route_rule_sets_update_done, updated, catalogSize)).show()
                        } else {
                            val errText = (listOfNotNull(catalogErr) + errors).joinToString("\n")
                            MaterialAlertDialogBuilder(requireContext())
                                .setTitle(R.string.route_update_rule_sets)
                                .setMessage(getString(R.string.route_rule_sets_update_partial, updated, catalogSize, errText))
                                .setPositiveButton(android.R.string.ok, null)
                                .show()
                        }
                    }
                }
            }
            R.id.action_ruleset_auto_update -> {
                io.nekohasekai.sagernet.ui.route.RuleSetAutoUpdateDialog.show(requireContext()) { interval ->
                    val label = io.nekohasekai.sagernet.route.RuleSets.formatUpdateInterval(requireContext(), interval)
                    snackbar(getString(R.string.rule_set_auto_update_saved, label)).show()
                }
            }
            R.id.action_reset_route -> {
                MaterialAlertDialogBuilder(activity).setTitle(R.string.confirm)
                    .setMessage(R.string.clear_profiles_message)
                    .setPositiveButton(R.string.yes) { _, _ ->
                        runOnDefaultDispatcher {
                            SagerDatabase.rulesDao.reset()
                            ruleAdapter.reload()
                            autoReloadServiceIfStarted()
                        }
                    }
                    .setNegativeButton(R.string.no, null)
                    .show()
            }
            R.id.action_manage_assets -> {
                startActivity(Intent(requireContext(), AssetsActivity::class.java))
            }
            R.id.action_preset_routes -> {
                val presets = arrayOf(
                    getString(R.string.preset_bypass_cn_apps),
                    getString(R.string.preset_proxy_foreign_apps),
                    getString(R.string.route_opt_block_ads)
                )
                MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.route_preset_title)
                    .setItems(presets) { _, which ->
                        runOnDefaultDispatcher {
                            when (which) {
                                0 -> {
                                    val rule = RuleEntity(
                                        name = getString(R.string.preset_bypass_cn_apps),
                                        packages = CN_APPS,
                                        outbound = -1L,
                                        enabled = true
                                    )
                                    ProfileManager.createRule(rule)
                                }
                                1 -> {
                                    val rule = RuleEntity(
                                        name = getString(R.string.preset_proxy_foreign_apps),
                                        packages = FOREIGN_APPS,
                                        outbound = 0L,
                                        enabled = true
                                    )
                                    ProfileManager.createRule(rule)
                                }
                                2 -> {
                                    val rule = RuleEntity(
                                        name = getString(R.string.route_opt_block_ads),
                                        domains = "domain:adservice.google.com\ndomain:admob.com\ndomain:doubleclick.net\ndomain:pangolin-sdk-toutiao.com",
                                        ruleset = "geosite-category-ads-all",
                                        outbound = -2L,
                                        enabled = true
                                    )
                                    ProfileManager.createRule(rule)
                                }
                            }
                            autoReloadServiceIfStarted()
                            onMainDispatcher {
                                snackbar(R.string.preset_applied_toast).show()
                                ruleAdapter.reload()
                            }
                        }
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
        return true
    }

    inner class RuleAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>(), ProfileManager.RuleListener, UndoSnackbarManager.Interface<RuleEntity> {

        val ruleList = ArrayList<RuleEntity>()
        suspend fun reload() {
            val rules = ProfileManager.getRules()
            ruleListView.post {
                ruleList.clear()
                ruleList.addAll(rules)
                ruleAdapter.notifyDataSetChanged()
                updateHealthBanner()
            }
        }

        init {
            runOnDefaultDispatcher {
                reload()
            }
        }

        override fun onCreateViewHolder(
            parent: ViewGroup,
            viewType: Int,
        ): RecyclerView.ViewHolder {
            return if (viewType == 0) {
                DocumentHolder(LayoutEmptyRouteBinding.inflate(layoutInflater, parent, false))
            } else {
                RuleHolder(LayoutRouteItemBinding.inflate(layoutInflater, parent, false))
            }
        }

        override fun getItemViewType(position: Int): Int {
            if (position == 0) return 0
            return 1
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is DocumentHolder) {
                holder.bind()
            } else if (holder is RuleHolder) {
                holder.bind(ruleList[position - 1])
            }
        }

        override fun getItemCount(): Int {
            return ruleList.size + 1
        }

        override fun getItemId(position: Int): Long {
            if (position == 0) return 0L
            return ruleList[position - 1].id
        }

        private val updated = HashSet<RuleEntity>()
        fun move(from: Int, to: Int) {
            if (from == to) return
            updated.addAll(reorderRuleItems(ruleList, from, to))
            notifyItemMoved(from, to)
        }

        fun commitMove() = runOnDefaultDispatcher {
            if (updated.isNotEmpty()) {
                SagerDatabase.rulesDao.updateRules(updated.toList())
                updated.clear()
                autoReloadServiceIfStarted()
            }
        }

        fun remove(index: Int) {
            ruleList.removeAt(index - 1)
            notifyItemRemoved(index)
        }

        override fun undo(actions: List<Pair<Int, RuleEntity>>) {
            for ((index, item) in actions) {
                ruleList.add(index - 1, item)
                notifyItemInserted(index)
            }
        }

        override fun commit(actions: List<Pair<Int, RuleEntity>>) {
            val rules = actions.map { it.second }
            runOnDefaultDispatcher {
                ProfileManager.deleteRules(rules)
                autoReloadServiceIfStarted()
            }
        }

        override suspend fun onAdd(rule: RuleEntity) {
            ruleListView.post {
                ruleList.add(rule)
                ruleAdapter.notifyItemInserted(ruleList.size)
                updateHealthBanner()
                autoReloadServiceIfStarted()
            }
        }

        override suspend fun onUpdated(rule: RuleEntity) {
            val index = ruleList.indexOfFirst { it.id == rule.id }
            if (index == -1) return
            ruleListView.post {
                ruleList[index] = rule
                ruleAdapter.notifyItemChanged(index + 1)
                updateHealthBanner()
                autoReloadServiceIfStarted()
            }
        }

        override suspend fun onRemoved(ruleId: Long) {
            val index = ruleList.indexOfFirst { it.id == ruleId }
            if (index == -1) {
                onMainDispatcher {
                    autoReloadServiceIfStarted()
                }
            } else ruleListView.post {
                ruleList.removeAt(index)
                ruleAdapter.notifyItemRemoved(index + 1)
                updateHealthBanner()
                autoReloadServiceIfStarted()
            }
        }

        override suspend fun onCleared() {
            ruleListView.post {
                ruleList.clear()
                ruleAdapter.notifyDataSetChanged()
                updateHealthBanner()
                autoReloadServiceIfStarted()
            }
        }

        inner class DocumentHolder(binding: LayoutEmptyRouteBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind() {
                itemView.setOnClickListener {
                    it.context.launchCustomTab("https://t.me/OwnBoxs")
                }
            }
        }

        inner class RuleHolder(binding: LayoutRouteItemBinding) : RecyclerView.ViewHolder(binding.root) {

            lateinit var rule: RuleEntity
            val profileName = binding.profileName
            val profileType = binding.profileType
            val routeOutbound = binding.routeOutbound
            val editButton = binding.edit
            val shareLayout = binding.share
            val enableSwitch = binding.enable

            fun bind(ruleEntity: RuleEntity) {
                rule = ruleEntity
                profileName.text = rule.displayName()
                profileType.text = rule.mkSummary()
                // 规则指向的单节点探测失败时，出站名直接标红并注明“连接失败”
                // （关掉总开关时会清空结果，这里只看内存，不在列表滚动时查库）
                val nodeFailed = rule.outbound > 0L && RouteNodeHealth.isFailed(rule.outbound)
                routeOutbound.text = if (nodeFailed) {
                    itemView.context.getString(
                        R.string.route_node_failed_suffix, rule.displayOutbound()
                    )
                } else {
                    rule.displayOutbound()
                }

                // 根据路由类型设置文字颜色
                val colorRes = when {
                    nodeFailed -> R.color.color_route_block              // 节点不可用：红色
                    rule.hasMissingOutbound() -> R.color.color_route_block
                    rule.outbound == -2L -> R.color.color_route_block   // 屏蔽：红色
                    rule.outbound == -1L -> R.color.color_route_direct  // 直连：绿色
                    rule.outbound == 0L -> R.color.color_route_proxy    // 代理：蓝色
                    else -> R.color.color_route_config                  // 配置：紫色
                }
                routeOutbound.setTextColor(ContextCompat.getColor(itemView.context, colorRes))

                itemView.setOnClickListener(null)
                itemView.isClickable = false
                itemView.isFocusable = false
                enableSwitch.setOnCheckedChangeListener(null)
                enableSwitch.isChecked = rule.enabled
                enableSwitch.setOnCheckedChangeListener { _, isChecked ->
                    runOnDefaultDispatcher {
                        rule.enabled = isChecked
                        SagerDatabase.rulesDao.updateRule(rule)
                        autoReloadServiceIfStarted()
                    }
                }
                editButton.setOnClickListener {
                    openRuleEditor(rule)
                }
            }
        }

    }

}
