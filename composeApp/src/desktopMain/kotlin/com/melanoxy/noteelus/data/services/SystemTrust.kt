package com.melanoxy.noteelus.data.services

import java.net.Socket
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager

// Java trusts only the authorities of its own runtime. On Windows, an antivirus that scans HTTPS
// (Avast and AVG do by default) or a company's proxy signs each connection again with a root it put
// in Windows's store: Java refused it, and Drive and the api boxes could not connect. So on Windows
// the app trusts both, Java's own and the roots Windows trusts, and nothing else
object SystemTrust {

    sealed interface Outcome {
        // Not Windows: Java's own authorities, as before
        data object JavasOwn : Outcome

        // Both, as the default TLS context of this process
        class Both(val context: SSLContext, val systemRoots: List<X509Certificate>, val millis: Long) : Outcome

        // Windows's store could not be read: Java's own authorities, as before
        class Unread(val reason: String) : Outcome
    }

    @Volatile
    var outcome: Outcome = Outcome.JavasOwn
        private set

    // First thing at start, before any connection: Ktor's Java engine takes the default context
    // when it makes its client, at its first request
    fun installAtStart() {
        outcome = install(System.getProperty("os.name").orEmpty(), ::windowsRoots, SSLContext::setDefault)
    }

    // Anything that goes wrong leaves Java's own trust in place: never less trust than before, and
    // never a crash at start
    internal fun install(osName: String, systemRoots: () -> KeyStore, setDefault: (SSLContext) -> Unit): Outcome {
        if (!osName.startsWith("Windows")) return Outcome.JavasOwn
        val start = System.nanoTime()
        return try {
            val windows = trustManagerOf(systemRoots())
            val roots = windows.acceptedIssuers.toList()
            check(roots.isNotEmpty()) { "Windows's store gave no root" }
            val context = eitherContext(trustManagerOf(null), windows)
            setDefault(context)
            Outcome.Both(context, roots, (System.nanoTime() - start) / 1_000_000)
        } catch (e: Exception) {
            Outcome.Unread(e.toString())
        } catch (e: LinkageError) {
            // jdk.crypto.mscapi or its native library missing from the runtime
            Outcome.Unread(e.toString())
        }
    }

    // The machine's and the user's trusted roots, as Windows gives them: certificates only, no key
    private fun windowsRoots(): KeyStore = KeyStore.getInstance("Windows-ROOT").apply { load(null, null) }

    // Java's own PKIX manager over a store, or over the runtime's authorities when there is none
    internal fun trustManagerOf(store: KeyStore?): X509ExtendedTrustManager =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
            .trustManagers.filterIsInstance<X509ExtendedTrustManager>().single()

    internal fun eitherContext(first: X509ExtendedTrustManager, second: X509ExtendedTrustManager): SSLContext =
        SSLContext.getInstance("TLS").apply { init(null, arrayOf(EitherTrustManager(first, second)), null) }
}

// Trusts a chain when either manager trusts it. Each makes every check of its own, the host name
// included, with the same socket or engine: nothing Java checks is left out. It is an extended
// manager, so that Java hands it the connection instead of wrapping it in checks of its own
internal class EitherTrustManager(
    private val first: X509ExtendedTrustManager,
    private val second: X509ExtendedTrustManager,
) : X509ExtendedTrustManager() {

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) =
        either { it.checkServerTrusted(chain, authType) }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) =
        either { it.checkServerTrusted(chain, authType, socket) }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) =
        either { it.checkServerTrusted(chain, authType, engine) }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) =
        either { it.checkClientTrusted(chain, authType) }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) =
        either { it.checkClientTrusted(chain, authType, socket) }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) =
        either { it.checkClientTrusted(chain, authType, engine) }

    override fun getAcceptedIssuers(): Array<X509Certificate> =
        (first.acceptedIssuers.asList() + second.acceptedIssuers.asList()).distinct().toTypedArray()

    // The first one's refusal is the one shown: it is Java's, as it was before
    private inline fun either(check: (X509ExtendedTrustManager) -> Unit) {
        try {
            check(first)
        } catch (refused: CertificateException) {
            try {
                check(second)
            } catch (alsoRefused: Exception) {
                refused.addSuppressed(alsoRefused)
                throw refused
            }
        }
    }
}
