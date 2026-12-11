package com.example.data

import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class NetworkMediaRepository(
    private val context: Context,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    val smbClient = SmbNetworkClient()

    fun getLocalWifiIpv4(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            val candidates = mutableListOf<Pair<String, String>>()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        candidates.add(iface.name.lowercase(Locale.US) to (addr.hostAddress ?: continue))
                    }
                }
            }
            candidates.firstOrNull { it.first.startsWith("wlan") || it.first.startsWith("eth") }?.second
                ?: candidates.firstOrNull()?.second
        }.getOrNull()
    }

    suspend fun parseRemoteM3u(url: String): Result<List<M3uChannel>> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(url.trim())
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code} fetching playlist")
                }
                val content = response.body?.string().orEmpty()
                parseM3uContent(content, baseUrl = url.trim())
            }
        }
    }

    suspend fun parseLocalM3u(uri: Uri): Result<List<M3uChannel>> = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                it.readText()
            } ?: error("Unable to open playlist file")
            parseM3uContent(content, baseUrl = null)
        }
    }

    fun parseM3uContent(rawText: String, baseUrl: String? = null): List<M3uChannel> {
        val channels = mutableListOf<M3uChannel>()
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var pendingTitle: String? = null
        var pendingGroup = "General"
        var pendingLogo: String? = null

        val logoRegex = Regex("""tvg-logo="([^"]+)"""")
        val groupRegex = Regex("""group-title="([^"]+)"""")

        for (line in lines) {
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                pendingLogo = logoRegex.find(line)?.groupValues?.getOrNull(1)
                pendingGroup = groupRegex.find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() } ?: "General"
                pendingTitle = line.substringAfterLast(',', "").trim().ifBlank { null }
            } else if (!line.startsWith("#")) {
                val resolvedUrl = resolveUrl(baseUrl, line)
                val title = pendingTitle
                    ?: resolvedUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Channel ${channels.size + 1}" }
                channels.add(
                    M3uChannel(
                        id = "${channels.size}_$resolvedUrl",
                        title = title,
                        url = resolvedUrl,
                        group = pendingGroup,
                        logoUrl = pendingLogo,
                        protocol = detectStreamProtocol(resolvedUrl)
                    )
                )
                pendingTitle = null
                pendingGroup = "General"
                pendingLogo = null
            }
        }
        return channels
    }

    /**
     * Live SSDP / UPnP Multicast discovery for DLNA MediaServers on local Wi-Fi.
     * Queries both MediaServer:1 and ContentDirectory:1 with dual bursts for UDP reliability.
     */
    suspend fun discoverDlnaDevices(timeoutMs: Int = 2600): List<DlnaDevice> = withContext(Dispatchers.IO) {
        val locations = linkedSetOf<String>()
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = runCatching {
            wifiManager?.createMulticastLock("wavior_ssdp")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        }.getOrNull()

        try {
            val searchTargets = listOf(
                "urn:schemas-upnp-org:device:MediaServer:1",
                "urn:schemas-upnp-org:service:ContentDirectory:1"
            )
            DatagramSocket().use { socket ->
                socket.reuseAddress = true
                socket.soTimeout = 350
                val group = InetAddress.getByName("239.255.255.250")

                fun sendBurst() {
                    searchTargets.forEach { st ->
                        val payload = buildString {
                            append("M-SEARCH * HTTP/1.1\r\n")
                            append("HOST: 239.255.255.250:1900\r\n")
                            append("MAN: \"ssdp:discover\"\r\n")
                            append("MX: 2\r\n")
                            append("ST: $st\r\n\r\n")
                        }.toByteArray(Charsets.UTF_8)
                        runCatching {
                            socket.send(DatagramPacket(payload, payload.size, group, 1900))
                        }
                    }
                }

                sendBurst()
                val startTime = System.currentTimeMillis()
                val deadline = startTime + timeoutMs
                var secondBurstSent = false
                val buffer = ByteArray(4096)

                while (System.currentTimeMillis() < deadline) {
                    if (!secondBurstSent && System.currentTimeMillis() - startTime > 650L) {
                        sendBurst()
                        secondBurstSent = true
                    }
                    val receivePacket = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(receivePacket)
                        val responseText = String(receivePacket.data, 0, receivePacket.length, Charsets.UTF_8)
                        val location = responseText.lines()
                            .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
                            ?.substringAfter(':')
                            ?.trim()
                        if (!location.isNullOrBlank()) {
                            locations.add(location)
                        }
                    } catch (_: SocketTimeoutException) {
                        // Continue listening until deadline
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        } finally {
            runCatching { multicastLock?.takeIf { it.isHeld }?.release() }
        }

        coroutineScope {
            locations.map { loc ->
                async(Dispatchers.IO) { fetchDlnaDeviceDescription(loc) }
            }.awaitAll()
                .filterNotNull()
                .distinctBy { it.udn }
                .sortedBy { it.friendlyName.lowercase(Locale.US) }
        }
    }

    /**
     * Live SMB Host Discovery combining Android NsdManager mDNS (_smb._tcp.)
     * AND parallel /24 local Wi-Fi subnet TCP port 445 probing for Windows/Samba/NAS servers.
     */
    suspend fun discoverSmbHosts(scanDurationMs: Long = 2400L): List<SmbHost> = withContext(Dispatchers.IO) {
        val discovered = ConcurrentHashMap<String, SmbHost>()

        coroutineScope {
            val mdnsJob = async { discoverSmbViaMdns(scanDurationMs, discovered) }
            val subnetJob = async { probeLocalSubnetForSmb(discovered) }
            mdnsJob.await()
            subnetJob.await()
        }

        discovered.values.sortedBy { it.hostName.lowercase(Locale.US) }
    }

    @Suppress("DEPRECATION")
    private suspend fun discoverSmbViaMdns(
        durationMs: Long,
        output: ConcurrentHashMap<String, SmbHost>
    ) {
        val nsdManager = runCatching {
            context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String?) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                val info = serviceInfo ?: return
                runCatching {
                    nsdManager.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(si: NsdServiceInfo?, errorCode: Int) {}
                        override fun onServiceResolved(resolved: NsdServiceInfo?) {
                            val ip = resolved?.host?.hostAddress ?: return
                            val name = resolved.serviceName?.takeIf { it.isNotBlank() } ?: ip
                            val port = resolved.port.takeIf { it > 0 } ?: 445
                            output[ip] = SmbHost(
                                hostName = name,
                                ipAddress = ip,
                                port = port,
                                discoverySource = "mDNS"
                            )
                        }
                    })
                }
            }
            override fun onServiceLost(serviceInfo: NsdServiceInfo?) {}
            override fun onDiscoveryStopped(serviceType: String?) {}
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
        }

        val started = runCatching {
            nsdManager.discoverServices("_smb._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
            true
        }.getOrDefault(false)

        if (started) {
            try {
                delay(durationMs)
            } finally {
                runCatching { nsdManager.stopServiceDiscovery(listener) }
            }
        }
    }

    private suspend fun probeLocalSubnetForSmb(output: ConcurrentHashMap<String, SmbHost>) {
        val localIp = getLocalWifiIpv4() ?: return
        val prefix = localIp.substringBeforeLast('.')
        val myLastOctet = localIp.substringAfterLast('.').toIntOrNull() ?: -1
        val semaphore = Semaphore(48)

        coroutineScope {
            (1..254).filter { it != myLastOctet }.map { hostOctet ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val targetIp = "$prefix.$hostOctet"
                        val open = runCatching {
                            Socket().use { sock ->
                                sock.connect(InetSocketAddress(targetIp, 445), 220)
                                true
                            }
                        }.getOrDefault(false)

                        if (open && !output.containsKey(targetIp)) {
                            val resolvedName = runCatching {
                                val inet = InetAddress.getByName(targetIp)
                                val canonical = inet.hostName
                                if (canonical.isNullOrBlank() || canonical == targetIp) {
                                    "SMB Server ($targetIp)"
                                } else {
                                    canonical.substringBefore('.')
                                }
                            }.getOrDefault("SMB Server ($targetIp)")

                            output.putIfAbsent(
                                targetIp,
                                SmbHost(
                                    hostName = resolvedName,
                                    ipAddress = targetIp,
                                    port = 445,
                                    discoverySource = "LAN :445"
                                )
                            )
                        }
                    }
                }
            }.awaitAll()
        }
    }

    private fun fetchDlnaDeviceDescription(locationUrl: String): DlnaDevice? {
        return runCatching {
            val req = Request.Builder().url(locationUrl).build()
            val xml = okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
            val parsedUrl = URL(locationUrl)
            var friendlyName = parsedUrl.host
            var manufacturer = "UPnP MediaServer"
            var modelName = ""
            var udn = locationUrl
            var controlUrl: String? = null
            var inContentDirectory = false
            var currentTag = ""

            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> currentTag = parser.name.orEmpty().substringAfter(':')
                    XmlPullParser.TEXT -> {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when (currentTag.lowercase(Locale.US)) {
                                "friendlyname" -> friendlyName = text
                                "manufacturer" -> manufacturer = text
                                "modelname" -> modelName = text
                                "udn" -> udn = text
                                "servicetype" -> inContentDirectory = text.contains("ContentDirectory", ignoreCase = true)
                                "controlurl" -> if (inContentDirectory && controlUrl == null) {
                                    controlUrl = resolveUrl(locationUrl, text)
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.orEmpty().substringAfter(':').equals("service", ignoreCase = true)) {
                            inContentDirectory = false
                        }
                        currentTag = ""
                    }
                }
                event = parser.next()
            }
            if (controlUrl == null) return null
            DlnaDevice(
                udn = udn,
                friendlyName = friendlyName,
                locationUrl = locationUrl,
                controlUrl = controlUrl,
                manufacturer = manufacturer,
                ipAddress = parsedUrl.host,
                modelName = modelName
            )
        }.getOrNull()
    }

    suspend fun browseDlnaContainer(
        controlUrl: String,
        objectId: String = "0"
    ): Result<List<LanBrowseItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val soapEnvelope = """
                <?xml version="1.0" encoding="utf-8"?>
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
                  <s:Body>
                    <u:Browse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
                      <ObjectID>$objectId</ObjectID>
                      <BrowseFlag>BrowseDirectChildren</BrowseFlag>
                      <Filter>*</Filter>
                      <StartingIndex>0</StartingIndex>
                      <RequestedCount>200</RequestedCount>
                      <SortCriteria></SortCriteria>
                    </u:Browse>
                  </s:Body>
                </s:Envelope>
            """.trimIndent()

            val request = Request.Builder()
                .url(controlUrl)
                .header("SOAPACTION", "\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\"")
                .post(soapEnvelope.toRequestBody("text/xml; charset=utf-8".toMediaType()))
                .build()

            val responseXml = okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("DLNA browse failed (HTTP ${resp.code})")
                resp.body?.string().orEmpty()
            }

            val didlXml = extractTagText(responseXml, "Result") ?: responseXml
            parseDidlLite(didlXml)
        }
    }

    suspend fun browseHttpOrWebDav(directoryUrl: String, preferWebDav: Boolean = false): Result<List<LanBrowseItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val normalized = if (directoryUrl.startsWith("http://") || directoryUrl.startsWith("https://")) {
                    directoryUrl.trim()
                } else {
                    "http://${directoryUrl.trim()}"
                }

                if (preferWebDav) {
                    val davItems = runCatching { browseViaWebDavPropfind(normalized) }.getOrNull()
                    if (!davItems.isNullOrEmpty()) return@runCatching davItems
                }

                val request = Request.Builder()
                    .url(normalized)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) WaviorPlayer/1.0")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        // Retry with WebDAV PROPFIND if GET wasn't allowed
                        val davItems = runCatching { browseViaWebDavPropfind(normalized) }.getOrNull()
                        if (!davItems.isNullOrEmpty()) return@runCatching davItems
                        error("Server returned HTTP ${response.code}")
                    }
                    val body = response.body?.string().orEmpty()
                    val hrefRegex = Regex("""href=["']([^"'#?]+)["']""", RegexOption.IGNORE_CASE)
                    val items = linkedMapOf<String, LanBrowseItem>()
                    val baseWithSlash = if (normalized.endsWith("/")) normalized else "$normalized/"

                    hrefRegex.findAll(body).forEach { match ->
                        val rawHref = match.groupValues[1].trim()
                        if (rawHref.isBlank() || rawHref == "../" || rawHref == "./" || rawHref == "/") return@forEach
                        val fullUrl = resolveUrl(baseWithSlash, rawHref)
                        val isDir = rawHref.endsWith("/")
                        val decodedName = Uri.decode(rawHref.trimEnd('/').substringAfterLast('/'))
                        val kind = if (isDir) null else SmbNetworkClient.classifyMediaExtension(decodedName)
                        if (isDir || kind != null || decodedName.lowercase(Locale.US).endsWith(".m3u8")) {
                            items[fullUrl] = LanBrowseItem(
                                id = fullUrl,
                                title = decodedName.ifBlank { fullUrl },
                                uri = fullUrl,
                                isDirectory = isDir,
                                mediaKind = kind
                            )
                        }
                    }
                    items.values.sortedWith(
                        compareByDescending<LanBrowseItem> { it.isDirectory }
                            .thenBy { it.title.lowercase(Locale.US) }
                    )
                }
            }
        }

    private fun browseViaWebDavPropfind(url: String): List<LanBrowseItem> {
        val propfindBody = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:propfind xmlns:D="DAV:">
              <D:prop>
                <D:displayname/>
                <D:resourcetype/>
                <D:getcontentlength/>
                <D:getcontenttype/>
              </D:prop>
            </D:propfind>
        """.trimIndent()

        val request = Request.Builder()
            .url(url)
            .method("PROPFIND", propfindBody.toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .header("Depth", "1")
            .build()

        val xml = okHttpClient.newCall(request).execute().use { resp ->
            if (resp.code !in 200..299) return emptyList()
            resp.body?.string().orEmpty()
        }

        val items = mutableListOf<LanBrowseItem>()
        val normalizedSelf = url.trimEnd('/')
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(StringReader(xml))
        var event = parser.eventType
        var href = ""
        var displayName = ""
        var isCollection = false
        var contentLength = 0L
        var insideResponse = false

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.orEmpty().substringAfter(':').lowercase(Locale.US)
                    when (tag) {
                        "response" -> {
                            insideResponse = true
                            href = ""
                            displayName = ""
                            isCollection = false
                            contentLength = 0L
                        }
                        "href" -> if (insideResponse) href = parser.nextText().trim()
                        "displayname" -> if (insideResponse) displayName = parser.nextText().trim()
                        "collection" -> if (insideResponse) isCollection = true
                        "getcontentlength" -> if (insideResponse) contentLength = parser.nextText().trim().toLongOrNull() ?: 0L
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.orEmpty().substringAfter(':').lowercase(Locale.US)
                    if (tag == "response" && insideResponse) {
                        val fullUrl = resolveUrl(url, href)
                        if (fullUrl.trimEnd('/') != normalizedSelf && href.isNotBlank()) {
                            val title = displayName.ifBlank {
                                Uri.decode(fullUrl.trimEnd('/').substringAfterLast('/'))
                            }
                            val kind = if (isCollection) null else SmbNetworkClient.classifyMediaExtension(title)
                            if (isCollection || kind != null) {
                                items.add(
                                    LanBrowseItem(
                                        id = fullUrl,
                                        title = title,
                                        uri = fullUrl,
                                        isDirectory = isCollection,
                                        sizeBytes = contentLength,
                                        mediaKind = kind
                                    )
                                )
                            }
                        }
                        insideResponse = false
                    }
                }
            }
            event = parser.next()
        }
        return items.sortedWith(
            compareByDescending<LanBrowseItem> { it.isDirectory }
                .thenBy { it.title.lowercase(Locale.US) }
        )
    }

    private fun extractTagText(xml: String, targetTag: String): String? {
        return runCatching {
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name.equals(targetTag, ignoreCase = true)) {
                    return parser.nextText()
                }
                event = parser.next()
            }
            null
        }.getOrNull()
    }

    private fun parseDidlLite(didlXml: String): List<LanBrowseItem> {
        val items = mutableListOf<LanBrowseItem>()
        runCatching {
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            parser.setInput(StringReader(didlXml))
            var event = parser.eventType
            var currentId = ""
            var currentTitle = ""
            var currentRes = ""
            var currentSize = 0L
            var currentClass = ""
            var currentProtocolInfo = ""
            var isContainer = false
            var insideEntry = false

            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.orEmpty().substringAfter(':')
                        when {
                            name.equals("container", ignoreCase = true) -> {
                                insideEntry = true
                                isContainer = true
                                currentId = parser.getAttributeValue(null, "id").orEmpty()
                                currentTitle = ""
                                currentRes = ""
                                currentSize = 0L
                                currentClass = ""
                                currentProtocolInfo = ""
                            }
                            name.equals("item", ignoreCase = true) -> {
                                insideEntry = true
                                isContainer = false
                                currentId = parser.getAttributeValue(null, "id").orEmpty()
                                currentTitle = ""
                                currentRes = ""
                                currentSize = 0L
                                currentClass = ""
                                currentProtocolInfo = ""
                            }
                            insideEntry && name.equals("title", ignoreCase = true) -> {
                                currentTitle = parser.nextText().trim()
                            }
                            insideEntry && name.equals("class", ignoreCase = true) -> {
                                currentClass = parser.nextText().trim().lowercase(Locale.US)
                            }
                            insideEntry && name.equals("res", ignoreCase = true) -> {
                                val sizeAttr = parser.getAttributeValue(null, "size")?.toLongOrNull() ?: 0L
                                val protoAttr = parser.getAttributeValue(null, "protocolInfo").orEmpty()
                                val urlText = parser.nextText().trim()
                                if (currentRes.isBlank() && urlText.isNotBlank()) {
                                    currentRes = urlText
                                    currentSize = sizeAttr
                                    currentProtocolInfo = protoAttr.lowercase(Locale.US)
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name.orEmpty().substringAfter(':')
                        if (name.equals("container", ignoreCase = true) || name.equals("item", ignoreCase = true)) {
                            if (currentTitle.isNotBlank() && (isContainer || currentRes.isNotBlank())) {
                                val kind = when {
                                    isContainer -> null
                                    currentClass.contains("audio") || currentProtocolInfo.contains("audio/") -> MediaKind.AUDIO
                                    currentClass.contains("video") || currentProtocolInfo.contains("video/") -> MediaKind.VIDEO
                                    else -> SmbNetworkClient.classifyMediaExtension(currentRes) ?: MediaKind.VIDEO
                                }
                                items.add(
                                    LanBrowseItem(
                                        id = currentId.ifBlank { currentRes },
                                        title = currentTitle,
                                        uri = if (isContainer) currentId else currentRes,
                                        isDirectory = isContainer,
                                        sizeBytes = currentSize,
                                        mediaKind = kind
                                    )
                                )
                            }
                            insideEntry = false
                        }
                    }
                }
                event = parser.next()
            }
        }
        return items.sortedWith(
            compareByDescending<LanBrowseItem> { it.isDirectory }
                .thenBy { it.title.lowercase(Locale.US) }
        )
    }

    private fun resolveUrl(baseUrl: String?, relative: String): String {
        if (relative.startsWith("http://", ignoreCase = true) ||
            relative.startsWith("https://", ignoreCase = true) ||
            relative.startsWith("rtsp://", ignoreCase = true) ||
            relative.startsWith("smb://", ignoreCase = true) ||
            relative.startsWith("content://", ignoreCase = true)
        ) {
            return relative
        }
        if (baseUrl.isNullOrBlank()) return relative
        return runCatching { URL(URL(baseUrl), relative).toString() }.getOrDefault(relative)
    }
}
