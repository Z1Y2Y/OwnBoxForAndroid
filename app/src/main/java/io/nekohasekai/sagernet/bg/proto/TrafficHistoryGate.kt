package io.nekohasekai.sagernet.bg.proto

/**
 * 补丁 57：「启用流量图表」开关的 :bg 侧状态。
 *
 * 只管“流量历史”（TrafficStatsRecorder 统计落库、LiveStatsRecorder 实时图表采样、
 * 核心应用/工具箱流量增量的提取）。开关在服务运行中切换时不重连：
 * - 关闭 → 下一轮循环先把开启期间已记下的增量落库，再清掉会话与实时图表（[Tick.CLEAR]），之后每轮 [Tick.OFF]；
 * - 重新开启 → 下一轮循环把各计数基线对齐到当前值（[Tick.REBASELINE]），关闭期间的流量不补记，之后 [Tick.ON]。
 *
 * 节点流量计数、路由/主节点健康的流量输入、活动出站跟踪与通知网速不受这里控制，
 * 每轮都照常计算（见 [TrafficLoopHealthInputs]）。
 */
internal class TrafficHistoryGate(initialEnabled: Boolean) {

    enum class Tick { ON, REBASELINE, CLEAR, OFF }

    @Volatile
    var enabled: Boolean = initialEnabled
        private set

    private var pending: Tick? = null

    /** @return true when the value changed. */
    @Synchronized
    fun setEnabled(value: Boolean): Boolean {
        if (value == enabled) return false
        enabled = value
        pending = if (value) Tick.REBASELINE else Tick.CLEAR
        return true
    }

    /** Called once at the start of every loop tick. */
    @Synchronized
    fun beginTick(): Tick {
        val p = pending
        pending = null
        return when {
            enabled && p == Tick.REBASELINE -> Tick.REBASELINE
            enabled -> Tick.ON
            p == Tick.CLEAR -> Tick.CLEAR
            else -> Tick.OFF
        }
    }
}

/**
 * 补丁 57：每轮循环交给路由/主节点健康（补丁 34/36/56）与主界面的流量输入。
 * 与流量图表开关无关，开关关闭时也必须每轮生成。
 */
internal class TrafficLoopHealthInputs(
    val transmittingIds: ArrayList<Long>,
    val routeTrafficTotals: HashMap<Long, LongArray>,
) {
    companion object {
        fun build(items: Map<Long, TrafficUpdater.TrafficLooperData>): TrafficLoopHealthInputs {
            val transmittingIds = arrayListOf<Long>()
            // 补丁 34：各节点累计收发字节，给路由节点健康做纯内存的“有 tx 没 rx”判断（不额外唤醒）
            val routeTrafficTotals = HashMap<Long, LongArray>(items.size)
            items.forEach { (id, item) ->
                if (id > 0L) {
                    if (item.hasTrafficDelta) transmittingIds.add(id)
                    routeTrafficTotals[id] = longArrayOf(item.tx, item.rx)
                }
            }
            return TrafficLoopHealthInputs(transmittingIds, routeTrafficTotals)
        }
    }
}
