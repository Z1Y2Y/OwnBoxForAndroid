package io.nekohasekai.sagernet.ui.route

import io.nekohasekai.sagernet.database.RuleEntity

/**
 * 路由编辑页的“已修改”判定：只比较真正会被 [RuleEntity] 保存的字段。
 *
 * 打开编辑页时界面控件会把当前值回填到显示上（`rr_*` 控件、下拉框、开关），
 * 这些回填即使碰巧写进了偏好缓存库，也不会改变规则的字段；反过来，
 * 只要某个会被保存的字段变了，就一定算修改。所以“返回时是否提示保存”
 * 用这份快照比较，而不是只看 `DataStore.dirty` 这个共享标志。
 */
object RouteDraft {

    /** 会被保存的字段的稳定签名；只用于比较，不作为持久化格式。 */
    fun signature(rule: RuleEntity): String = buildString {
        appendField(rule.name)
        appendField(rule.config)
        appendField(rule.domains)
        appendField(rule.ip)
        appendField(rule.port)
        appendField(rule.sourcePort)
        appendField(rule.network)
        appendField(rule.source)
        appendField(rule.protocol)
        appendField(rule.ruleset)
        appendField(rule.outbound.toString())
        appendField(rule.packages.sorted().joinToString("\n"))
    }

    private fun StringBuilder.appendField(value: String) {
        // 带长度前缀，避免字段内容里的分隔符造成两段不同状态拼出同一个签名
        append(value.length).append(':').append(value).append('\n')
    }
}
