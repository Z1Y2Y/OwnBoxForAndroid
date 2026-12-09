package io.nekohasekai.sagernet.route

import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.database.RuleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteNodeHealthTest {

    private fun node(id: Long, type: Int = ProxyEntity.TYPE_SS) = ProxyEntity().apply {
        this.id = id
        this.type = type
    }

    @Test
    fun targets_onlyEnabledRulesBoundToExistingNodes() {
        val rules = listOf(
            RuleEntity(id = 1L, enabled = true, outbound = 10L),
            RuleEntity(id = 2L, enabled = false, outbound = 11L),   // disabled -> skip
            RuleEntity(id = 3L, enabled = true, outbound = 0L),     // proxy default -> skip
            RuleEntity(id = 4L, enabled = true, outbound = -1L),    // direct -> skip
            RuleEntity(id = 5L, enabled = true, outbound = 99L),    // profile deleted -> skip
            RuleEntity(id = 6L, enabled = true, outbound = 10L),    // same node again -> deduped
        )
        val profiles = mapOf(10L to node(10L), 11L to node(11L))

        val targets = routeNodeTargets(rules) { profiles[it] }

        assertEquals(listOf(10L), targets.map { it.id })
    }

    @Test
    fun targets_skipBalancerGroups() {
        val rules = listOf(
            RuleEntity(id = 1L, enabled = true, outbound = 20L),
            RuleEntity(id = 2L, enabled = true, outbound = 21L),
        )
        val profiles = mapOf(
            20L to node(20L, ProxyEntity.TYPE_BALANCER),
            21L to node(21L),
        )

        val targets = routeNodeTargets(rules) { profiles[it] }

        assertEquals(listOf(21L), targets.map { it.id })
    }

    @Test
    fun failingRules_matchEnabledRouteRulesOfFailedNodes() {
        val rules = listOf(
            RuleEntity(id = 1L, name = "Telegram", enabled = true, outbound = 30L),
            RuleEntity(id = 2L, name = "Disabled", enabled = false, outbound = 30L),
            RuleEntity(id = 3L, name = "Healthy", enabled = true, outbound = 31L),
            RuleEntity(id = 4L, name = "Direct", enabled = true, outbound = -1L),
        )

        val failing = failingRules(rules, setOf(30L))

        assertEquals(1, failing.size)
        assertEquals(1L, failing[0].id)
        assertTrue(failingRules(rules, emptySet()).isEmpty())
    }

    @Test
    fun alertSignature_isStableAndIgnoresDuplicates() {
        val a = listOf(
            RuleEntity(id = 7L, enabled = true, outbound = 30L),
            RuleEntity(id = 3L, enabled = true, outbound = 30L),
            RuleEntity(id = 3L, enabled = true, outbound = 30L),
        )
        val b = listOf(
            RuleEntity(id = 3L, enabled = true, outbound = 30L),
            RuleEntity(id = 7L, enabled = true, outbound = 30L),
        )

        assertEquals(routeNodeAlertSignature(a), routeNodeAlertSignature(b))
        assertEquals("3,7", routeNodeAlertSignature(a))
        assertFalse(routeNodeAlertSignature(a) == routeNodeAlertSignature(listOf(RuleEntity(id = 1L))))
    }
}
