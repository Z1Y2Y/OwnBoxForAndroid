package io.nekohasekai.sagernet.group

import io.nekohasekai.sagernet.*
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.GroupManager
import io.nekohasekai.sagernet.database.ProxyGroup
import io.nekohasekai.sagernet.database.SubscriptionBean
import io.nekohasekai.sagernet.fmt.AbstractBean
import io.nekohasekai.sagernet.fmt.http.HttpBean
import io.nekohasekai.sagernet.fmt.hysteria.HysteriaBean
import io.nekohasekai.sagernet.fmt.naive.NaiveBean
import io.nekohasekai.sagernet.fmt.trojan.TrojanBean
import io.nekohasekai.sagernet.fmt.trojan_go.TrojanGoBean
import io.nekohasekai.sagernet.fmt.v2ray.StandardV2RayBean
import io.nekohasekai.sagernet.fmt.v2ray.isTLS
import io.nekohasekai.sagernet.ktx.*
import kotlinx.coroutines.*
import io.nekohasekai.sagernet.database.SagerDatabase
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

@Suppress("EXPERIMENTAL_API_USAGE")
abstract class GroupUpdater {

    abstract suspend fun doUpdate(
        proxyGroup: ProxyGroup,
        subscription: SubscriptionBean,
        userInterface: GroupManager.Interface?,
        byUser: Boolean
    )

    data class Progress(
        var max: Int
    ) {
        var progress by AtomicInteger()
    }

    protected suspend fun forceResolve(
        profiles: List<AbstractBean>, groupId: Long?
    ) = coroutineScope {
        val ipv6Mode = DataStore.ipv6Mode
        val lookupPool = newFixedThreadPoolContext(5, "DNS Lookup")
        val lookupJobs = mutableListOf<Job>()
        val progress = Progress(profiles.size)
        if (groupId != null) {
            GroupUpdater.progress[groupId] = progress
            GroupManager.postReload(groupId)
        }
        val ipv6First = ipv6Mode >= IPv6Mode.PREFER

        for (profile in profiles) {
            when (profile) {
                // SNI rewrite unsupported
                is NaiveBean -> continue
            }

            if (profile.serverAddress.isIpAddress()) continue

            lookupJobs.add(launch(lookupPool) {
                try {
                    val physicalNet = if (
                        DataStore.enableFakeDns &&
                        DataStore.serviceState.started &&
                        DataStore.serviceMode == Key.MODE_VPN
                    ) {
                        SagerNet.resolveActivePhysicalNetwork()
                    } else {
                        null
                    }
                    val results = if (physicalNet != null) {
                        // FakeDNS
                        physicalNet
                            .getAllByName(profile.serverAddress)
                            .filterNotNull()
                    } else {
                        // System DNS is enough (when VPN connected, it uses v2ray-core)
                        InetAddress.getAllByName(profile.serverAddress).filterNotNull()
                    }
                    if (results.isEmpty()) error("empty response")
                    rewriteAddress(profile, results, ipv6First)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logs.d("Lookup ${profile.serverAddress} failed: ${e.readableMessage}", e)
                }
                if (groupId != null && isActive) {
                    progress.progress++
                    GroupManager.postReload(groupId)
                }
            })
        }

        try {
            lookupJobs.joinAll()
        } finally {
            lookupPool.close()
        }
    }

    protected fun rewriteAddress(
        bean: AbstractBean, addresses: List<InetAddress>, ipv6First: Boolean
    ) {
        val address = addresses.sortedBy { if (ipv6First) (it !is Inet6Address) else (it !is Inet4Address) }[0].hostAddress

        with(bean) {
            when (this) {
                is HttpBean -> {
                    if (isTLS() && sni.isBlank()) sni = bean.serverAddress
                }
                is TrojanBean -> {
                    if (sni.isBlank()) sni = bean.serverAddress
                }
                is StandardV2RayBean -> {
                    if (security == "tls" || security == "reality" || realityPubKey.isNotBlank()) {
                        if (sni.isBlank()) sni = bean.serverAddress
                    }
                }
                is TrojanGoBean -> {
                    if (sni.isBlank()) sni = bean.serverAddress
                }
                is HysteriaBean -> {
                    if (sni.isBlank()) sni = bean.serverAddress
                }
                is io.nekohasekai.sagernet.fmt.tuic.TuicBean -> {
                    if (sni.isBlank()) sni = bean.serverAddress
                }
                is moe.matsuri.nb4a.proxy.anytls.AnyTLSBean -> {
                    if (sni.isNullOrBlank()) sni = bean.serverAddress
                }
                is io.nekohasekai.sagernet.fmt.juicity.JuicityBean -> {
                    if (sni.isBlank()) sni = bean.serverAddress
                }
            }

            bean.serverAddress = address
        }
    }

    companion object {

        internal class UpdateToken(val groupId: Long, val token: Long) :
            AbstractCoroutineContextElement(UpdateToken) {
            companion object Key : CoroutineContext.Key<UpdateToken>
        }

        val updating = Collections.synchronizedSet<Long>(mutableSetOf())
        val progress = Collections.synchronizedMap<Long, Progress>(mutableMapOf())
        private val activeJobs = Collections.synchronizedMap<Long, Job>(mutableMapOf())
        private val activeTokens = Collections.synchronizedMap<Long, Long>(mutableMapOf())
        private val tokenGenerator = AtomicLong(0L)

        fun startUpdate(proxyGroup: ProxyGroup, byUser: Boolean) {
            runOnDefaultDispatcher {
                executeUpdate(proxyGroup, byUser)
            }
        }

        fun cancelUpdate(proxyGroup: ProxyGroup): Boolean {
            return cancelUpdate(proxyGroup.id)
        }

        fun cancelUpdate(groupId: Long): Boolean {
            val wasUpdating: Boolean
            val job: Job?
            synchronized(updating) {
                wasUpdating = updating.remove(groupId)
                progress.remove(groupId)
                activeTokens.remove(groupId)
                job = activeJobs.remove(groupId)
            }
            job?.cancel()
            if (wasUpdating || job != null) {
                runOnDefaultDispatcher {
                    GroupManager.postReload(groupId)
                }
            }
            return wasUpdating || job != null
        }

        suspend fun executeUpdate(proxyGroup: ProxyGroup, byUser: Boolean): Boolean {
            val token = synchronized(updating) {
                if (!updating.add(proxyGroup.id)) return false
                val nextToken = tokenGenerator.incrementAndGet()
                activeTokens[proxyGroup.id] = nextToken
                nextToken
            }

            return supervisorScope {
                val succeeded = AtomicBoolean(false)
                val updateJob = launch(
                    context = UpdateToken(proxyGroup.id, token),
                    start = CoroutineStart.LAZY
                ) {
                    try {
                        GroupManager.postReload(proxyGroup.id)

                        val subscription = proxyGroup.subscription
                        if (subscription == null) {
                            return@launch
                        }
                        val connected = io.nekohasekai.sagernet.bg.SubscriptionUpdater.isServiceConnectedAcrossProcesses()
                        val connMode = DataStore.subscriptionUpdateConnectionMode
                        val userInterface = GroupManager.userInterface
                        // Patch 55: loopback subscriptions are fetched locally and directly.
                        val loopback = isLoopbackSubscriptionUrl(subscription.link)

                        if (!loopback && connMode == 1 && !connected) {
                            if (byUser) {
                                userInterface?.onUpdateFailure(
                                    proxyGroup,
                                    app.getString(R.string.subscription_proxy_only_not_connected)
                                )
                            }
                            return@launch
                        }

                        if (byUser && ((!loopback && connMode != 2 && subscription.link?.startsWith("http://") == true) || subscription.updateWhenConnectedOnly) && !connected) {
                            if (userInterface == null || !userInterface.confirm(app.getString(R.string.update_subscription_warning))) {
                                return@launch
                            }
                        }

                        currentCoroutineContext().ensureActive()
                        // Work on a detached Room object. Failed downloads must not mutate the UI model.
                        val candidate = checkNotNull(SagerDatabase.groupDao.getById(proxyGroup.id))
                        val source = checkNotNull(candidate.subscription)
                        check(source.link == subscription.link) { "Subscription changed, retry" }
                        RawUpdater.doUpdate(candidate, source, userInterface, byUser)
                        succeeded.set(true)
                    } catch (_: CancellationException) {
                        Logs.d("Subscription update cancelled for group ${proxyGroup.id}")
                    } catch (e: Throwable) {
                        Logs.w(e)
                        if (byUser && isCurrentToken(proxyGroup.id, token)) {
                            GroupManager.userInterface?.onUpdateFailure(proxyGroup, e.readableMessage)
                        }
                    } finally {
                        finishUpdateInternal(proxyGroup, token)
                    }
                }

                val shouldStart = synchronized(updating) {
                    if (activeTokens[proxyGroup.id] == token) {
                        activeJobs[proxyGroup.id] = updateJob
                        true
                    } else {
                        false
                    }
                }
                if (!shouldStart) {
                    updateJob.cancel()
                    return@supervisorScope false
                }

                updateJob.start()
                updateJob.join()
                succeeded.get()
            }
        }

        private fun isCurrentToken(groupId: Long, token: Long): Boolean {
            return synchronized(updating) {
                activeTokens[groupId] == token
            }
        }

        suspend fun finishUpdate(proxyGroup: ProxyGroup) {
            val token = currentCoroutineContext()[UpdateToken]?.takeIf { it.groupId == proxyGroup.id }?.token
            finishUpdateInternal(proxyGroup, token)
        }

        private suspend fun finishUpdateInternal(proxyGroup: ProxyGroup, expectedToken: Long?) {
            val shouldPost = synchronized(updating) {
                if (expectedToken != null && activeTokens[proxyGroup.id] != expectedToken) {
                    return@synchronized false
                }
                activeTokens.remove(proxyGroup.id)
                activeJobs.remove(proxyGroup.id)
                updating.remove(proxyGroup.id)
                progress.remove(proxyGroup.id)
                true
            }
            if (shouldPost) {
                withContext(NonCancellable) {
                    GroupManager.postUpdate(proxyGroup)
                }
            }
        }

    }

}