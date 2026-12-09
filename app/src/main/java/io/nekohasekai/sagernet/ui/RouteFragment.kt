package io.nekohasekai.sagernet.ui

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.SwitchCompat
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
import io.nekohasekai.sagernet.route.routeNodeAlertSignature
import io.nekohasekai.sagernet.route.routeNodeOutboundIds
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
    private var healthBannerText: android.widget.TextView? = null
    private var healthBannerAction: View? = null
    private var healthSwitch: SwitchCompat? = null
    private var lastAlertSignature: String? = null

    // 从失败详情里点规则去改：回来只重测这条规则涉及的节点
    private var editingRuleId = 0L
    private var editingOutboundBefore = 0L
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
        runOnDefaultDispatcher {
            val rule = runCatching { SagerDatabase.rulesDao.getById(ruleId) }.getOrNull()
            val affected = routeNodeOutboundIds(beforeOutbound, rule?.outbound ?: 0L)
            if (affected.isEmpty()) return@runOnDefaultDispatcher
            // 只重测这条规则改前/改后的节点；这次已经测通的其他节点不动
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
        updateHealthBanner()
        if (healthSwitch == null) bindHealthSwitch()
        healthSwitch?.isChecked = RouteNodeHealth.isEnabled()
        // 打开/回到路由页：先吃掉配置页刚测过、后台服务已写入的结果，只补测过期节点。
        // 20 秒内重复进出不再重复扫；通过 5 分钟 / 失败 3 分钟内的结果直接复用。
        RouteNodeHealth.check(
            context = context?.applicationContext,
            force = false,
            minIntervalMs = 20_000L,
        )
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
        healthBannerAction = view.findViewById(R.id.route_health_banner_action)
        healthBanner?.setOnClickListener {
            if (!RouteNodeHealth.checking) showHealthDialog()
        }
        healthBannerAction?.setOnClickListener {
            if (!RouteNodeHealth.checking) showHealthDialog()
        }
        RouteNodeHealth.addListener(healthListener)
        updateHealthBanner()

        ruleListView = view.findViewById(R.id.route_list)
        updateBottomPadding()
        ruleListView.layoutManager = FixedLinearLayoutManager(ruleListView)
        ruleAdapter = RuleAdapter()
        ProfileManager.addListener(ruleAdapter)
        ruleListView.adapter = ruleAdapter
        // actionLayout 的开关在菜单布局完成后才挂上，先试一次、再等一帧补一次
        bindHealthSwitch()
        toolbar.post { if (healthSwitch == null) bindHealthSwitch() }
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

    private fun failingLines(failing: List<RuleEntity>): String =
        failing.joinToString("\n") { "• " + it.displayName() + " → " + it.displayOutbound() }

    /** 顶部告警条：探测中显示进度，有失败节点时标红列出受影响的路由规则。 */
    private fun updateHealthBanner() {
        val banner = healthBanner ?: return
        val text = healthBannerText ?: return
        val action = healthBannerAction
        if (!RouteNodeHealth.isEnabled()) {
            banner.visibility = View.GONE
            action?.visibility = View.VISIBLE
            return
        }
        if (RouteNodeHealth.checking) {
            banner.visibility = View.VISIBLE
            text.setTextColor(ContextCompat.getColor(requireContext(), R.color.color_route_config))
            text.setText(R.string.route_node_checking)
            action?.visibility = View.GONE
            return
        }
        val failing = currentFailingRules()
        if (failing.isEmpty()) {
            banner.visibility = View.GONE
            action?.visibility = View.VISIBLE
            return
        }
        banner.visibility = View.VISIBLE
        text.setTextColor(ContextCompat.getColor(requireContext(), R.color.color_route_block))
        text.text = getString(R.string.route_node_failed_banner, failingLines(failing))
        action?.visibility = View.VISIBLE
    }

    /** 同一批失败在一个会话里只弹一次详情对话框，避免反复打扰。 */
    private fun maybeShowHealthDialog() {
        if (!RouteNodeHealth.isEnabled()) return
        val failing = currentFailingRules()
        if (failing.isEmpty()) {
            lastAlertSignature = null
            return
        }
        val signature = routeNodeAlertSignature(failing)
        if (signature == lastAlertSignature) return
        lastAlertSignature = signature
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

    /** 右上角总开关：关掉后不自动探测、不闪现、不发通知，并直接清掉告警。 */
    private fun bindHealthSwitch() {
        val item = toolbar.menu.findItem(R.id.action_route_node_health) ?: return
        val actionView = item.actionView ?: return
        val switch = actionView.findViewById<SwitchCompat>(R.id.route_health_switch) ?: return
        healthSwitch = switch
        switch.isChecked = RouteNodeHealth.isEnabled()
        switch.setOnCheckedChangeListener { _, checked ->
            // 仅仅是代码回写状态时不要触发开关逻辑
            if (checked == RouteNodeHealth.isEnabled()) return@setOnCheckedChangeListener
            applyHealthEnabled(checked)
        }
        actionView.setOnClickListener { switch.toggle() }
    }

    private fun applyHealthEnabled(enabled: Boolean) {
        DataStore.routeNodeHealthEnabled = enabled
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
        healthBannerAction?.visibility = View.VISIBLE
        lastAlertSignature = null
        if (::ruleAdapter.isInitialized) {
            ruleAdapter.notifyItemRangeChanged(1, ruleAdapter.ruleList.size)
        }
    }

    override fun onMenuItemClick(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_new_route -> {
                startActivity(Intent(context, RouteSettingsActivity::class.java))
            }
            R.id.action_check_route_nodes -> {
                if (!RouteNodeHealth.isEnabled()) {
                    snackbar(R.string.route_node_health_turned_off).show()
                } else {
                    RouteNodeHealth.check(context = context?.applicationContext, force = true)
                }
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
                autoReloadServiceIfStarted()
            }
        }

        override suspend fun onUpdated(rule: RuleEntity) {
            val index = ruleList.indexOfFirst { it.id == rule.id }
            if (index == -1) return
            ruleListView.post {
                ruleList[index] = rule
                ruleAdapter.notifyItemChanged(index + 1)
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
                autoReloadServiceIfStarted()
            }
        }

        override suspend fun onCleared() {
            ruleListView.post {
                ruleList.clear()
                ruleAdapter.notifyDataSetChanged()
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
