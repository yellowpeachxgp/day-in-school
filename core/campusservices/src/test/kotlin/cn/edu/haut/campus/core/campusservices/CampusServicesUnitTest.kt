package cn.edu.haut.campus.core.campusservices

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.ZoneId

class CampusServicesUnitTest {
    @get:Rule
    val authStorage = TemporaryFolder()

    @Before
    fun isolateAuthStorage() {
        CampusCloudOidcHelper.configurePersistentAuthStorageDir(authStorage.root)
    }


    @Test
    fun officialServiceRoutePolicy_enforcesHttpsAndDomainWhitelist() {
        assertTrue(OfficialServiceRoutePolicy.isAllowedMainFrameUrl("https://libspace.haut.edu.cn/mspace/index"))
        assertTrue(OfficialServiceRoutePolicy.isAllowedMainFrameUrl("https://wslib.haut.edu.cn/h5/index.html"))
        assertTrue(OfficialServiceRoutePolicy.isAllowedMainFrameUrl("https://mapp.haut.edu.cn/cas/login"))
        assertTrue(OfficialServiceRoutePolicy.isAllowedMainFrameUrl("https://jwglxt.haut.edu.cn/jwglxt"))

        // Reject HTTP, file, javascript, content, and external domains
        assertFalse(OfficialServiceRoutePolicy.isAllowedMainFrameUrl("http://libspace.haut.edu.cn/mspace/index"))
        assertFalse(OfficialServiceRoutePolicy.isAllowedMainFrameUrl("file:///android_asset/secret.txt"))
        assertFalse(OfficialServiceRoutePolicy.isAllowedMainFrameUrl("javascript:alert(1)"))
        assertFalse(OfficialServiceRoutePolicy.isAllowedMainFrameUrl("content://cn.edu.haut.campus/file"))
        assertFalse(OfficialServiceRoutePolicy.isAllowedMainFrameUrl("https://evil-haut.edu.cn.attacker.com/login"))

        // Cover URL sanitization strips query/fragment and blocks untrusted hosts
        assertEquals(
            "https://img.hwlsp.cn/book/cover123.jpg",
            OfficialServiceRoutePolicy.sanitizeCoverUrl("https://img.hwlsp.cn/book/cover123.jpg?token=secret#frag")
        )
        assertEquals(
            "",
            OfficialServiceRoutePolicy.sanitizeCoverUrl("https://evil.example.com/cover.jpg")
        )
    }

    @Test
    fun wanxiaoProtocolParser_parsesRoomAndDevicePayloadsCorrectly() {
        val roomJson = """
            {
              "code_": "0",
              "result_": "true",
              "body": "{\"result\":\"0\",\"existflag\":\"2\",\"roomlist\":[{\"roomfullname\":\"莲花街3号楼-412\",\"roomverify\":\"3-412-V\"}]}"
            }
        """.trimIndent()
        val roomBody = WanxiaoProtocolParser.parseEnvelopeBody(roomJson)
        val boundRooms = WanxiaoProtocolParser.parseBoundRooms(roomBody)
        assertEquals(1, boundRooms.size)
        assertEquals("莲花街3号楼-412", boundRooms.first().roomName)
        assertEquals("3-412-V", boundRooms.first().roomVerify)

        val billJson = """
            {
              "code_": "0",
              "result_": "true",
              "body": {
                "result": "0",
                "modlist": [
                  {
                    "devicename": "照明电表",
                    "bussnesstype": "0",
                    "odd": "58.40度",
                    "todayuse": "3.20度",
                    "sumbuy": "1240.50度",
                    "status": "正常"
                  },
                  {
                    "devicename": "冷水表",
                    "bussnesstype": "1",
                    "odd": "12.00吨",
                    "todayuse": "0.35吨",
                    "sumbuy": "85.60吨",
                    "status": "正常"
                  }
                ]
              }
            }
        """.trimIndent()
        val billBody = WanxiaoProtocolParser.parseEnvelopeBody(billJson)
        val devices = WanxiaoProtocolParser.parseDevices(billBody)
        assertEquals(2, devices.size)

        val elec = devices.first { it.category == UtilityMeterCategory.ELECTRICITY }
        assertEquals("照明电表", elec.name)
        assertEquals("58.40度", elec.balanceRaw)
        val parsedToday = WanxiaoProtocolParser.parseElectricTodayUseKwh(elec.todayUseRaw)
        assertNotNull(parsedToday)
        assertEquals(3.20, parsedToday!!.first, 0.001)
        assertEquals("kWh", parsedToday.second)
    }

    @Test
    fun wanxiaoFormPostTransport_blocksWhenTransportUnverifiedAndEncodesPostBody() {
        val unverifiedTransport = WanxiaoFormPostTransport(
            verificationState = UtilityTransportVerificationState.TRANSPORT_UNVERIFIED
        )
        try {
            kotlinx.coroutines.runBlocking {
                unverifiedTransport.postForm(
                    method = "getbindroom",
                    payload = JSONObject().put("account", "202401020304"),
                    allowUnverifiedTransport = false
                )
            }
            fail("Expected UnverifiedTransportBlockedException when allowUnverifiedTransport = false")
        } catch (expected: UtilityTransportException.UnverifiedTransportBlockedException) {
            assertTrue(expected.message!!.contains("待核验"))
        }

        // Rejects endpoint URL with query string
        try {
            WanxiaoFormPostTransport.validateCleanHttpsEndpoint(
                "https://xqh5.17wanxiao.com/smartWaterAndElectricityService/SWAEServlet?account=202401020304"
            )
            fail("Expected SecurityViolationException when query parameters exist in URL")
        } catch (expected: UtilityTransportException.SecurityViolationException) {
            assertTrue(expected.message!!.contains("查询参数"))
        }

        val encodedBytes = WanxiaoFormPostTransport.encodeFormBody(
            customerCode = "43",
            method = "getbindroom",
            paramJson = "{\"cmd\":\"getbindroom\",\"account\":\"202401020304\"}"
        )
        val encodedText = String(encodedBytes, StandardCharsets.UTF_8)
        assertTrue(encodedText.startsWith("customercode=43&method=getbindroom&param="))
        assertFalse(encodedText.startsWith("?"))
    }

    @Test
    fun utilityAccountSecureStore_masksSensitiveAccountNumber() {
        assertEquals("2024****0304", UtilityAccountSecureStore.maskAccount("202401020304"))
        assertEquals("1**4", UtilityAccountSecureStore.maskAccount("1234"))
    }

    @Test
    fun utilitySamplingPolicy_enforcesIntervalsAndRejectsCrossMidnightAndDuplicateDevices() {
        val zone = ZoneId.of("Asia/Shanghai")
        val tenAm = LocalDateTime.of(2026, 11, 1, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val tenTwentyAm = LocalDateTime.of(2026, 11, 1, 10, 20).atZone(zone).toInstant().toEpochMilli()
        val elevenFiveAm = LocalDateTime.of(2026, 11, 1, 11, 5).atZone(zone).toInstant().toEpochMilli()

        // Daytime < 60m -> false; >= 60m -> true
        assertFalse(UtilitySamplingPolicy.shouldSample(tenAm, tenTwentyAm))
        assertTrue(UtilitySamplingPolicy.shouldSample(tenAm, elevenFiveAm))

        // Cross-midnight request (started 23:59, finished 00:01 next day) -> discarded
        val beforeMidnight = LocalDateTime.of(2026, 11, 1, 23, 59, 30).atZone(zone).toInstant().toEpochMilli()
        val afterMidnight = LocalDateTime.of(2026, 11, 2, 0, 0, 30).atZone(zone).toInstant().toEpochMilli()
        val sampleRoom = OnlineUtilityRoomSnapshot(
            roomId = "room-1",
            roomName = "3-412",
            devices = listOf(
                OnlineUtilityDevice("照明电表", UtilityMeterCategory.ELECTRICITY, "50度", "3.5度", "100度", "正常")
            ),
            fetchedAtEpochMs = afterMidnight
        )
        val crossMidnightMerged = UtilitySamplingPolicy.mergeDailySamples(
            existingSamples = emptyList(),
            rooms = listOf(sampleRoom),
            startedAtEpochMs = beforeMidnight,
            finishedAtEpochMs = afterMidnight
        )
        assertTrue(crossMidnightMerged.isEmpty())

        // Duplicate device names in same room -> discarded
        val dupRoom = OnlineUtilityRoomSnapshot(
            roomId = "room-1",
            roomName = "3-412",
            devices = listOf(
                OnlineUtilityDevice("照明电表", UtilityMeterCategory.ELECTRICITY, "50度", "3.5度", "100度", "正常"),
                OnlineUtilityDevice("照明电表", UtilityMeterCategory.ELECTRICITY, "40度", "2.1度", "100度", "正常")
            ),
            fetchedAtEpochMs = tenAm
        )
        val dupMerged = UtilitySamplingPolicy.mergeDailySamples(
            existingSamples = emptyList(),
            rooms = listOf(dupRoom),
            startedAtEpochMs = tenAm,
            finishedAtEpochMs = tenAm + 500L
        )
        assertTrue(dupMerged.isEmpty())
    }

    @Test
    fun libraryCatalogSnapshot_parsesDetailAndHoldings() {
        val rawJson = """
            {
              "kind": "detail",
              "title": "深入理解计算机系统",
              "coverUrl": "https://img.hwlsp.cn/cover/csapp.jpg?tracking=1",
              "bibliography": "著者：Randal E. Bryant\n出版社：机械工业出版社",
              "description": "计算机系统经典教材",
              "holdings": [
                {
                  "location": "莲花街自然科学借阅室",
                  "lines": ["索书号：TP301/B915", "条码号：012345"],
                  "status": "可借",
                  "shelf": "3楼A区"
                },
                {
                  "location": "莲花街自然科学借阅室",
                  "lines": ["索书号：TP301/B915", "条码号：012346"],
                  "status": "借出",
                  "shelf": "3楼A区"
                }
              ]
            }
        """.trimIndent()
        val snapshot = LibraryCatalogSnapshot.parseSnapshot(rawJson, pageGeneration = 2L)
        assertTrue(snapshot is CatalogPageSnapshot.Detail)
        val detail = (snapshot as CatalogPageSnapshot.Detail).detail
        assertEquals("深入理解计算机系统", detail.title)
        assertEquals("https://img.hwlsp.cn/cover/csapp.jpg", detail.coverUrl)
        assertEquals(2, detail.totalHoldingsCount)
        assertEquals(1, detail.availableHoldingsCount)

        // Protocol-relative ddimg cover URL is upgraded to https://
        assertEquals(
            "https://img3m1.ddimg.cn/22/24/29359561-1_w_6.jpg",
            OfficialServiceRoutePolicy.sanitizeCoverUrl("//img3m1.ddimg.cn/22/24/29359561-1_w_6.jpg")
        )

        // Search URL uses Huiwen OPAC strSearchType, strText & optr parameters
        val searchUrl = LibraryCatalogSnapshot.buildSearchUrl("数据结构", "keyword")
        assertTrue(searchUrl.contains("strSearchType=keyword"))
        assertTrue(searchUrl.contains("strText="))
        assertTrue(searchUrl.contains("optr="))

        val callNoSearchUrl = LibraryCatalogSnapshot.buildSearchUrl("TP311", "callno")
        assertTrue(callNoSearchUrl.contains("strSearchType=callno"))
        assertTrue(callNoSearchUrl.contains("optr=%E5%89%8D%E6%96%B9%E5%8C%B9%E9%85%8D"))

        val syncScript = OfficialWebScripts.buildLibspaceSearchSyncScript("数据结构", "all")
        assertTrue(syncScript.contains("idx.opac"))
        assertTrue(syncScript.contains("search/param"))
    }

    @Test
    fun hautLibraryOpacClient_parsesSearchAndDetailResponsesCorrectly() {
        val sampleSearchJson = """
            {
              "code": 0,
              "msg": null,
              "data": {
                "total": 12,
                "dataList": [
                  {
                    "bibId": "m7e3788925dc6cfeb9cd7d3a74db7fae2",
                    "title": "数据结构:C语言版",
                    "author": "严蔚敏, 李冬梅编著",
                    "publisher": "人民邮电出版社",
                    "pub_year": "2022.01",
                    "isbn": "978-7-115-57666-8",
                    "callno": ["TP311.12-43/30-2.2"],
                    "docTypeDesc": "中文图书",
                    "itemCount": 2,
                    "circCount": 1,
                    "abstract": "数据结构经典教材",
                    "holdings": "[{\"location\":\"总馆 - X81 八楼西书库\",\"tempLocation\":\"总馆 - 01 嵩山路流通库\",\"callNo\":\"TP311.12-43/30-2.2\",\"barCode\":\"111856016\",\"status\":\"可借\",\"dueDate\":null,\"shelfMark\":\"03架A面\"},{\"location\":\"总馆 - X81 八楼西书库\",\"tempLocation\":\"总馆 - X81 八楼西书库\",\"callNo\":\"TP311.12-43/30-2.2\",\"barCode\":\"111856017\",\"status\":\"借出\",\"dueDate\":\"2026-11-20\",\"shelfMark\":null}]"
                  },
                  {
                    "bibId": "m_null_fields_book",
                    "title": "电子馆藏测试书目",
                    "author": null,
                    "publisher": null,
                    "pub_year": null,
                    "isbn": null,
                    "callno": null,
                    "docTypeDesc": null,
                    "itemCount": 0,
                    "circCount": 0,
                    "abstract": null,
                    "holdings": null
                  }
                ]
              }
            }
        """.trimIndent()

        val pageResult = HautLibraryOpacClient.parseSearchResponse(
            rawJson = sampleSearchJson,
            keyword = "数据结构",
            field = LibrarySearchField.ALL,
            page = 1,
            pageSize = 20
        )
        assertEquals(12, pageResult.totalCount)
        assertEquals(2, pageResult.books.size)
        val book = pageResult.books.first()
        assertEquals("数据结构:C语言版", book.title)
        assertEquals("m7e3788925dc6cfeb9cd7d3a74db7fae2", book.bibId)
        assertEquals("TP311.12-43/30-2.2", book.callNo)
        assertEquals(1, book.availableCount)
        assertEquals(2, book.totalCount)
        assertEquals(2, book.inlineHoldings.size)
        assertTrue(book.inlineHoldings.first().isAvailable)
        assertEquals("架位：03架A面", book.inlineHoldings.first().shelf)
        assertFalse(book.inlineHoldings.first().lines.any { it.contains("null") })

        val nullBook = pageResult.books[1]
        assertEquals("电子馆藏测试书目", nullBook.title)
        assertEquals("", nullBook.bibliography)
        assertEquals("", nullBook.summary)
        assertEquals("可借 0 / 馆藏 0 册", nullBook.resources)
        assertTrue(nullBook.inlineHoldings.isEmpty())

        assertEquals("数据结构", HautLibraryOpacClient.normalizeSearchKeyword("《数据结构》", LibrarySearchField.ALL))
        assertEquals("978-7-115-57666-8", HautLibraryOpacClient.normalizeSearchKeyword("ISBN: 978-7-115-57666-8", LibrarySearchField.ISBN))
        assertEquals("TP311", HautLibraryOpacClient.normalizeSearchKeyword("索书号：tp311", LibrarySearchField.CALL_NO))

        val detailInfoJson = """
            {
              "code": 0,
              "data": {
                "map": {
                  "baseInfo": {
                    "map": {
                      "title": "傲慢与偏见",
                      "callno": ["I561.44/1-12"]
                    }
                  },
                  "detailInfo": {
                    "map": {
                      "出版发行项": "北京:<a style='color:#006fcc' href='{meta}/#/search'>作家出版社</a>,2024.5",
                      "学科主题": "<a href='#'>长篇小说</a>-英国-近代"
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val parsedDetail = HautLibraryOpacClient.parseBookDetailPayloads(
            fallbackBook = nullBook,
            infoJson = detailInfoJson,
            holdingsJson = null
        )
        assertEquals("傲慢与偏见", parsedDetail.title)
        assertEquals("I561.44/1-12", parsedDetail.callNo)
        assertTrue(parsedDetail.bibliography.contains("出版发行项：北京:作家出版社,2024.5"))
        assertTrue(parsedDetail.bibliography.contains("学科主题：长篇小说-英国-近代"))

        val rawHttp11 = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 20\r\n\r\n{\"code\":0,\"data\":[]}"
        val parsedHttpBody = HautLibraryOpacClient.readHttp11Response(
            java.io.ByteArrayInputStream(rawHttp11.toByteArray(StandardCharsets.UTF_8))
        )
        assertEquals("{\"code\":0,\"data\":[]}", parsedHttpBody)

        val rawChunkedHttp11 = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\na\r\n{\"code\":0,\r\na\r\n\"data\":[]}\r\n0\r\n\r\n"
        val parsedChunkedBody = HautLibraryOpacClient.readHttp11Response(
            java.io.ByteArrayInputStream(rawChunkedHttp11.toByteArray(StandardCharsets.UTF_8))
        )
        assertEquals("{\"code\":0,\"data\":[]}", parsedChunkedBody)

        val extendJson = """
            {
              "code": 0,
              "data": {
                "m7e3788925dc6cfeb9cd7d3a74db7fae2": [
                  {
                    "_id": "9787115576668",
                    "imageUrl": "//img3m1.ddimg.cn/22/24/29359561-1_w_6.jpg"
                  }
                ]
              }
            }
        """.trimIndent()
        val coverMap = HautLibraryOpacClient.parseExtend3CoverMap(extendJson)
        assertEquals(
            "https://img3m1.ddimg.cn/22/24/29359561-1_w_6.jpg",
            coverMap["m7e3788925dc6cfeb9cd7d3a74db7fae2"]
        )
    }

    @Test
    fun xiaomiExpressClient_resolvesNonBlankOaidAndVaidInUserSignal() {
        val hex16Regex = Regex("^[0-9a-f]{16}$")
        val derivedOaid = XiaomiExpressApi.resolveOaid(null, userId = "284910293", candidate = "")
        val derivedVaid = XiaomiExpressApi.resolveVaid(null, userId = "284910293", candidate = null)
        assertTrue("Derived OAID must be 16-char hex", hex16Regex.matches(derivedOaid))
        assertTrue("Derived VAID must be 16-char hex", hex16Regex.matches(derivedVaid))
        assertTrue("OAID and VAID should be distinct", derivedOaid != derivedVaid)
        assertEquals(
            "Fallback must be deterministic for the same user",
            derivedVaid,
            XiaomiExpressApi.resolveVaid(null, userId = "284910293", candidate = "0000000000000000")
        )
        assertEquals(
            "All-zero UUID must be rejected in favor of deterministic ID",
            derivedOaid,
            XiaomiExpressApi.resolveOaid(null, userId = "284910293", candidate = "00000000-0000-0000-0000-000000000000")
        )
        assertEquals(
            "Valid explicit VAID should be preserved",
            "a1b2c3d4e5f60718",
            XiaomiExpressApi.resolveVaid(null, userId = "284910293", candidate = "a1b2c3d4e5f60718")
        )

        val wrappedJson = XiaomiExpressApi.wrapBody(
            context = null,
            plain = """{"info":{"limit":29,"phones":["13800138000"],"deletedMailNos":[],"modifiedMailNos":[]}}""",
            userId = "284910293",
            oaidIn = "",
            vaidIn = ""
        )
        val root = org.json.JSONObject(wrappedJson)
        val userSignal = root.getJSONObject("userSignal")
        assertEquals(derivedOaid, userSignal.getString("oaid"))
        assertEquals(derivedVaid, userSignal.getString("vaid"))
        assertEquals("284910293", userSignal.getString("userId"))
        assertTrue(userSignal.getString("vaid").isNotBlank())
        assertTrue(userSignal.getString("oaid").isNotBlank())
    }

    @Test
    fun legalNoticeManifest_filesExistAndContainUpstreamCommitAndLicense() {
        val rootDir = sequenceOf(File("."), File(".."), File("../.."))
            .map { it.canonicalFile }
            .firstOrNull { File(it, "THIRD_PARTY_NOTICES.md").exists() }
        assertNotNull("Repository root with THIRD_PARTY_NOTICES.md must exist", rootDir)

        val licenseFile = File(rootDir!!, "licenses/HAUTPocket-MIT.txt")
        val noticesFile = File(rootDir, "THIRD_PARTY_NOTICES.md")
        val provenanceFile = File(rootDir, "docs/HAUTPOCKET_MIGRATION_PROVENANCE.md")

        assertTrue(licenseFile.exists())
        assertTrue(noticesFile.exists())
        assertTrue(provenanceFile.exists())

        val licenseText = licenseFile.readText()
        assertTrue(licenseText.contains("MIT License"))
        assertTrue(licenseText.contains("HAUTPocket contributors"))

        val noticesText = noticesFile.readText()
        assertTrue(noticesText.contains("rainthink-vanilla"))
        assertTrue(noticesText.contains("aa83d6f7200ebde4a816e91191f19d9990563362"))
        assertTrue(noticesText.contains("MIT"))
    }

    @Test
    fun campusServiceProviderRegistry_isolatesHautProvidersAndRejectsUnknownSchools() {
        val registry = CampusServiceProviderRegistry.Default
        val hautId = cn.edu.haut.campus.core.domain.SchoolDirectory.HAUT_SCHOOL_ID
        val otherSchool = cn.edu.haut.campus.core.model.SchoolId("other-university")

        assertNotNull(registry.libraryCatalog(hautId))
        assertNotNull(registry.librarySeats(hautId))
        assertNotNull(registry.utilities(hautId))
        assertEquals(null, registry.libraryCatalog(otherSchool))
        assertEquals(null, registry.librarySeats(otherSchool))
        assertEquals(null, registry.utilities(otherSchool))

        val unsupportedStatus = registry.capabilityStatus(
            otherSchool,
            cn.edu.haut.campus.core.model.CapabilityKind.UTILITIES
        )
        assertFalse(unsupportedStatus.providerSupports)
        assertFalse(unsupportedStatus.isAvailable)
        assertEquals(
            cn.edu.haut.campus.core.model.CapabilityState.UNSUPPORTED,
            unsupportedStatus.state
        )

        val hautDefaultStatus = registry.capabilityStatus(
            hautId,
            cn.edu.haut.campus.core.model.CapabilityKind.LIBRARY_CATALOG
        )
        assertTrue(hautDefaultStatus.providerSupports)
        assertFalse(hautDefaultStatus.isAvailable)
        assertEquals(
            cn.edu.haut.campus.core.model.CapabilityState.NEEDS_VERIFICATION,
            hautDefaultStatus.state
        )
    }

    @Test
    fun hautLibrarySeatAuthClient_parsesTokenAndUserInfoAndBuildsSyncScript() {
        val sampleJwt = "eyJhbGciOiJIUzUxMiJ9.eyJsb2dpbl91c2VyX2tleSI6ImQxMDhjZDQzIn0.sig12345"
        assertEquals(
            sampleJwt,
            HautLibrarySeatAuthClient.normalizeRawToken("Bearer $sampleJwt")
        )
        assertEquals(
            sampleJwt,
            HautLibrarySeatAuthClient.extractTokenFromUrl(
                "https://wslib.haut.edu.cn/h5/index.html?token=$sampleJwt#/seatPage/SelectRoom/SelectRoom"
            )
        )

        val authUrl = OfficialServiceRoutePolicy.buildAuthenticatedSeatBookingUrl(sampleJwt)
        assertEquals(
            "https://wslib.haut.edu.cn/h5/index.html?token=$sampleJwt#/seatPage/SelectRoom/SelectRoom",
            authUrl
        )
        assertTrue(OfficialServiceRoutePolicy.isAllowedMainFrameUrl(authUrl))

        val okUserInfoJson = """
            {"msg":"成功","code":200,"data":{"cardNo":"5508025","userName":"张三","department":"信息科学与工程学院","userNo":"231040600206","breakNum":"0"}}
        """.trimIndent()
        val parsedUser = HautLibrarySeatAuthClient.parseUserInfoResponse(okUserInfoJson)
        assertNotNull(parsedUser)
        assertEquals("231040600206", parsedUser!!.userNo)
        assertEquals("张三", parsedUser.userName)

        val expiredJson = """
            {"msg":"请求访问：/spacelink/api/h5user/my/userinfo，认证失败，无法访问系统资源","code":401}
        """.trimIndent()
        assertEquals(null, HautLibrarySeatAuthClient.parseUserInfoResponse(expiredJson))

        val syncScript = OfficialWebScripts.buildLibraryTokenSyncScript(sampleJwt, navigateToSelectRoom = true)
        assertTrue(syncScript.contains("localStorage.setItem('hzd_token', bearer)"))
        assertTrue(syncScript.contains("getApp().globalData.token = bearer"))
        assertTrue(syncScript.contains("#/seatPage/SelectRoom/SelectRoom"))

        val mySeatUrl = OfficialServiceRoutePolicy.buildAuthenticatedMySeatManageUrl(sampleJwt)
        assertEquals(
            "https://wslib.haut.edu.cn/h5/index.html?token=$sampleJwt#/pages/SeatBooking/SeatBooking",
            mySeatUrl
        )
        assertTrue(OfficialServiceRoutePolicy.isAllowedMainFrameUrl(mySeatUrl))
    }

    @Test
    fun hautLibrarySeatAuthClient_parsesBookingStatusAndActionsAndLeaveRules() {
        val waitingSignInJson = """
            {
              "msg": "操作成功",
              "code": 200,
              "data": {
                "id": 918273,
                "seatId": 10086,
                "seatName": "A086",
                "regionName": "莲花街图书馆 三楼A区",
                "buildingLayerRegionId": 15,
                "bookingStatus": "1",
                "startDate": "2099-11-02 08:00:00",
                "endDate": "2099-11-02 22:00:00"
              }
            }
        """.trimIndent()
        val waitingRecord = HautLibrarySeatAuthClient.parseCurrentBookingResponse(waitingSignInJson)
        assertNotNull(waitingRecord)
        assertEquals(918273L, waitingRecord!!.bookingId)
        assertEquals("莲花街图书馆 三楼A区", waitingRecord.regionName)
        assertEquals("A086", waitingRecord.seatName)
        assertEquals(LibrarySeatBookingStatus.FULFILLED, waitingRecord.status)
        assertFalse(waitingRecord.hasStarted())
        assertTrue(waitingRecord.canSignIn)
        assertTrue(waitingRecord.canCancel)
        assertFalse(waitingRecord.canLeave)
        assertFalse(waitingRecord.canSignOut)

        val startedUncheckedRecord = waitingRecord.copy(startDate = "2020-01-01 08:00:00")
        assertTrue(startedUncheckedRecord.hasStarted())
        assertEquals(0L, startedUncheckedRecord.remainingSecondsBeforeStart())
        assertTrue(startedUncheckedRecord.canSignOut)

        val studyingJson = """
            {
              "msg": "操作成功",
              "code": 200,
              "data": {
                "id": 918274,
                "regionName": "莲花街图书馆 四楼B区",
                "seatName": "B102",
                "bookingStatus": "2",
                "startDate": "2026-11-02 09:00:00",
                "endDate": "2026-11-02 22:00:00"
              }
            }
        """.trimIndent()
        val studyingRecord = HautLibrarySeatAuthClient.parseCurrentBookingResponse(studyingJson)
        assertNotNull(studyingRecord)
        assertEquals(LibrarySeatBookingStatus.LEARNING, studyingRecord!!.status)
        assertFalse(studyingRecord.canCancel)
        assertTrue(studyingRecord.canLeave)
        assertTrue(studyingRecord.canRenew)
        assertTrue(studyingRecord.canSignOut)

        val awayJson = """
            {
              "msg": "操作成功",
              "code": 200,
              "data": {
                "id": 918275,
                "regionName": "嵩山路图书馆 二楼自习室",
                "seatName": "C018",
                "bookingStatus": "3",
                "startDate": "2026-11-02 14:00:00",
                "endDate": "2026-11-02 21:30:00",
                "shotLeaveTime": "2026-11-02 15:10:00",
                "longShortLeave": 1
              }
            }
        """.trimIndent()
        val awayRecord = HautLibrarySeatAuthClient.parseCurrentBookingResponse(awayJson)
        assertNotNull(awayRecord)
        assertEquals(LibrarySeatBookingStatus.LEAVING, awayRecord!!.status)
        assertTrue(awayRecord.canReturnFromLeave)
        assertTrue(awayRecord.canSignOut)
        assertFalse(awayRecord.canLeave)

        val emptyCurrentJson = """
            {"msg":"操作成功","code":200,"data":{"id":null,"bookingStatus":null}}
        """.trimIndent()
        assertEquals(null, HautLibrarySeatAuthClient.parseCurrentBookingResponse(emptyCurrentJson))

        val listJson = """
            {
              "total": 2,
              "rows": [
                {
                  "id": 918270,
                  "regionName": "莲花街图书馆 三楼A区",
                  "seatName": "A086",
                  "bookingStatus": "6",
                  "startDate": "2026-11-01 08:30:00",
                  "endDate": "2026-11-01 18:00:00"
                },
                {
                  "id": 918269,
                  "regionName": "莲花街图书馆 五楼C区",
                  "seatName": "C012",
                  "bookingStatus": "5",
                  "startDate": "2026-10-31 14:00:00",
                  "endDate": "2026-10-31 20:00:00"
                }
              ],
              "code": 200,
              "msg": "查询成功"
            }
        """.trimIndent()
        val historyList = HautLibrarySeatAuthClient.parseBookingListResponse(listJson)
        assertEquals(2, historyList.size)
        assertEquals(LibrarySeatBookingStatus.SIGNED_OUT, historyList[0].status)
        assertEquals(LibrarySeatBookingStatus.CANCELLED, historyList[1].status)

        val ruleJson = """
            {
              "msg": "操作成功",
              "code": 200,
              "rule": {
                "r1007": "30",
                "r1052": "120"
              }
            }
        """.trimIndent()
        assertEquals(30 to 120, HautLibrarySeatAuthClient.parseRuleLeaveMinutes(ruleJson))

        val cancelSuccessOutcome = HautLibrarySeatAuthClient.parseActionOutcome(
            rawJson = """{"code":200,"msg":"取消预约成功"}""",
            action = LibrarySeatActionType.CANCEL_BOOKING
        )
        assertTrue(cancelSuccessOutcome.success)
        assertEquals("取消预约成功", cancelSuccessOutcome.message)

        val leaveFailOutcome = HautLibrarySeatAuthClient.parseActionOutcome(
            rawJson = """{"code":500,"msg":"当前时段暂不支持长暂离"}""",
            action = LibrarySeatActionType.LONG_LEAVE
        )
        assertFalse(leaveFailOutcome.success)
        assertEquals("当前时段暂不支持长暂离", leaveFailOutcome.message)

        val startedCancelBlockedOutcome = HautLibrarySeatAuthClient.parseActionOutcome(
            rawJson = """{"code":-500,"msg":"当前预约已开始，不能取消预约"}""",
            action = LibrarySeatActionType.CANCEL_BOOKING
        )
        assertFalse(startedCancelBlockedOutcome.success)
        assertTrue(HautLibrarySeatAuthClient.isCancelBlockedByStartedWindow(startedCancelBlockedOutcome))

        val autoSignOffSuccessOutcome = HautLibrarySeatAuthClient.resolveStartedBookingCancelFallback(
            cancelOutcome = startedCancelBlockedOutcome,
            signOffOutcome = LibrarySeatActionOutcome(success = true, message = "已成功签退并释放座位", rawCode = 200)
        )
        assertTrue(autoSignOffSuccessOutcome.success)
        assertTrue(autoSignOffSuccessOutcome.message.contains("签退释放"))

        val gateSignInPendingOutcome = HautLibrarySeatAuthClient.resolveStartedBookingCancelFallback(
            cancelOutcome = startedCancelBlockedOutcome,
            signOffOutcome = LibrarySeatActionOutcome(success = false, message = "请先签到", rawCode = 666)
        )
        assertFalse(gateSignInPendingOutcome.success)
        assertTrue(gateSignInPendingOutcome.message.contains("刷脸入馆"))
        assertTrue(gateSignInPendingOutcome.message.contains("签退释放"))
    }

    @Test
    fun dualEngineReservationPlanner_computesArbitraryTargetTAndThreeAlarms() {
        val zone = ZoneId.of("Asia/Shanghai")
        val earlyNow = LocalDateTime.of(2026, 11, 2, 20, 0).atZone(zone).toInstant().toEpochMilli()
        val targetDate = java.time.LocalDate.of(2026, 11, 3)

        listOf("07:00", "08:45", "12:10", "20:59").forEach { targetT ->
            val parsedTime = DualEngineReservationPlanner.parseTargetLocalTime(targetT)
            val calc = DualEngineReservationPlanner.computeSchedule(
                planId = "plan_test_$targetT",
                targetDate = targetDate,
                targetTime = parsedTime,
                nowEpochMillis = earlyNow
            )
            assertEquals(calc.fireAtEpochMillis - 30 * 60_000L, calc.precheckAtEpochMillis)
            assertEquals(calc.fireAtEpochMillis - 5 * 60_000L, calc.finalCheckAtEpochMillis)
            assertEquals("ARMED", calc.precheckInitialStatus)
            assertEquals("ARMED", calc.finalCheckInitialStatus)
            assertEquals("ARMED", calc.fireInitialStatus)
            assertEquals(3, calc.alarmSpecs.size)
            assertEquals(3, calc.alarmSpecs.map { it.requestCode }.distinct().size)
            assertEquals(
                listOf(TripleScheduleStage.PRECHECK, TripleScheduleStage.FINAL_CHECK, TripleScheduleStage.FIRE),
                calc.alarmSpecs.map { it.stage }
            )
        }

        // Out-of-window rejection
        try {
            DualEngineReservationPlanner.computeSchedule(
                planId = "plan_invalid",
                targetDate = targetDate,
                targetTime = DualEngineReservationPlanner.parseTargetLocalTime("06:30"),
                nowEpochMillis = earlyNow
            )
            fail("Expected out-of-window rejection for 06:30")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("窗口"))
        }

        // Late creation between T-30m and T-5m immediately marks precheckInitialStatus = PRECHECK_LATE_OK
        val target0845 = LocalDateTime.of(2026, 11, 3, 8, 45).atZone(zone).toInstant().toEpochMilli()
        val lateNow = target0845 - 20 * 60_000L
        val lateCalc = DualEngineReservationPlanner.computeSchedule(
            planId = "plan_late",
            targetDate = targetDate,
            targetTime = DualEngineReservationPlanner.parseTargetLocalTime("08:45"),
            nowEpochMillis = lateNow
        )
        assertEquals("PRECHECK_LATE_OK", lateCalc.precheckInitialStatus)
        assertEquals("ARMED", lateCalc.finalCheckInitialStatus)
        assertEquals(10_000L, BookingExecutionMode.CLOUD_HOSTED.priceMicropeach)
        assertEquals(1.0, BookingExecutionMode.CLOUD_HOSTED.pricePeach, 0.0001)
    }

    @Test
    fun parcelHubEngine_blocksOtpSmsAndEnforcesProviderAuthorityMatrix() {
        // OTP / verification SMS must NEVER be extracted as pickup code
        val otpSms = "【工商银行】您的登录验证码为 384920，切勿向他人泄露。"
        assertEquals(null, ParcelHubEngine.resolvePickupCodeFromText(otpSms))

        // Real campus station SMS extracts pickup code + station name
        val stationSms = "【菜鸟驿站】您的顺丰包裹已到莲花街南苑菜鸟驿站，请凭取件码 4-12-3086 取件。"
        val extracted = ParcelHubEngine.resolvePickupCodeFromText(stationSms)
        assertNotNull(extracted)
        assertEquals("4-12-3086", extracted!!.pickupCode)
        assertEquals("SHELF_CODE", extracted.codeType)

        // Unofficial platform live sync is fail-closed in production
        try {
            ParcelHubEngine.enforceProviderAuthority(
                providerId = "parcel.taobao.cainiao",
                isBackgroundPoll = false,
                isProduction = true,
                sandboxOverride = false
            )
            fail("Expected SecurityException for parcel.taobao.cainiao in production")
        } catch (expected: SecurityException) {
            assertTrue(expected.message!!.contains("RESEARCH_SANDBOX_ONLY"))
        }

        // Manual import, SMS local rule & Xiaomi personal assistant are allowed
        ParcelHubEngine.enforceProviderAuthority("parcel.manual", isBackgroundPoll = false, isProduction = true)
        ParcelHubEngine.enforceProviderAuthority("parcel.notification-parser", isBackgroundPoll = false, isProduction = true)
        ParcelHubEngine.enforceProviderAuthority("parcel.xiaomi.personal-assistant", isBackgroundPoll = false, isProduction = true)

        // Xiaomi phone URL extraction & MiuiExpressCrypto round-trip
        val loginUrlWithPhone = "https://account.xiaomi.com/fe/service/login?_user=13812345678&sid=assistant"
        assertEquals("13812345678", XiaomiPassportClient.extractPhoneFromUrl(loginUrlWithPhone))
        assertEquals("138****5678", XiaomiPassportClient.maskPhone("13812345678"))
        val plainBody = """{"info":{"limit":29,"phones":["13812345678"]}}"""
        val encrypted = MiuiExpressCrypto.encode(plainBody)
        assertEquals(plainBody, MiuiExpressCrypto.decode(encrypted))
    }

    @Test
    fun campusCloudOidcHelper_generatesValidPkceAndIdempotencyKeys() {
        val tx = CampusCloudOidcHelper.buildLocalOrRemoteTransaction(
            installEphemeralId = "inst_test_12345678",
            cloudBaseUrl = "https://cloud.xpeach.codes"
        )
        assertEquals("S256", tx.pkce.codeChallengeMethod)
        assertTrue(tx.pkce.codeVerifier.length >= 43)
        assertTrue(tx.authorizeUrl.contains("code_challenge_method=S256"))
        assertEquals(
            "dis:reservation:ord-123:debit:v1",
            CampusCloudOidcHelper.buildDebitIdempotencyKey("ord-123")
        )
        assertEquals(
            "dis:reservation:ord-123:refund:v1",
            CampusCloudOidcHelper.buildRefundIdempotencyKey("ord-123")
        )

        // Cloud URL allowlist blocks HTTP and untrusted domains
        assertNotNull(CampusCloudOidcHelper.validateAllowedCloudUrl("https://campus.yellowpeachxgp.com/api/v1/me"))
        try {
            CampusCloudOidcHelper.validateAllowedCloudUrl("http://campus.yellowpeachxgp.com/api/v1/me")
            fail("Expected SecurityException for cleartext HTTP cloud URL")
        } catch (_: SecurityException) {
        }
        try {
            CampusCloudOidcHelper.validateAllowedCloudUrl("https://evil.example.com/api/v1/me")
            fail("Expected SecurityException for untrusted cloud host")
        } catch (_: SecurityException) {
        }

        // Library seat origin & Xiaomi WebView allowlist prevent prefix-spoofing attacks
        assertTrue(OfficialServiceRoutePolicy.isLibrarySeatOrigin("https://wslib.haut.edu.cn/h5/index.html"))
        assertFalse(OfficialServiceRoutePolicy.isLibrarySeatOrigin("https://wslib.haut.edu.cn.evil.com/h5/index.html"))
        assertTrue(OfficialServiceRoutePolicy.isAllowedXiaomiWebUrl("https://account.xiaomi.com/pass/serviceLogin"))
        assertTrue(OfficialServiceRoutePolicy.isAllowedXiaomiWebUrl("https://api.assistant.miui.com/sts"))
        assertFalse(OfficialServiceRoutePolicy.isAllowedXiaomiWebUrl("http://account.xiaomi.com/pass/serviceLogin"))
        assertFalse(OfficialServiceRoutePolicy.isAllowedXiaomiWebUrl("https://account.xiaomi.com.evil.com/pass"))
    }

    @Test
    fun nullLiteralSanitizers_stripJsonNullStringsAcrossParcelAndLibraryPayloads() {
        val obj = JSONObject()
            .put("pickup_code", JSONObject.NULL)
            .put("station_name", "null")
            .put("item_title", "中通快递 · null")
            .put("carrier_name", "中通快递")
        assertEquals(null, obj.optNullableCleanString("pickup_code"))
        assertEquals(null, obj.optNullableCleanString("station_name"))
        assertEquals("中通快递", obj.optCleanString("item_title"))
        assertEquals("中通快递", obj.optCleanString("carrier_name"))
        assertEquals("默认驿站", "null".cleanNullLiteral("默认驿站"))
        assertEquals(null, "undefined".cleanNullableLiteral())
        val syncScript = OfficialWebScripts.buildLibraryTokenSyncScript("tok_1234567890", navigateToSelectRoom = false)
        assertTrue(syncScript.contains("__hautNullScrubberInstalled"))
        assertTrue(syncScript.contains("07:30-22:00"))
    }

    @Test
    fun wslibSpringBootMessageCodes_translateAndClassifyOpeningAndDuplicateErrors() {
        val raw10079 = "No message found under code 'seat.10079' for locale ''."
        val raw10057 = "No message found under code 'seat.10057' for locale ''."
        val raw10062 = "No message found under code 'seat.10062' for locale ''."

        assertEquals(
            "未到07:00开放时间或该时段内已有生效预约",
            HautLibrarySeatAuthClient.translateWslibDiagnosticMessage(raw10079)
        )
        assertEquals(
            "只能预约1天之内的时间(含当天)",
            HautLibrarySeatAuthClient.translateWslibDiagnosticMessage(raw10057)
        )
        assertEquals(
            "本座位已锁定 请稍后再试!",
            HautLibrarySeatAuthClient.translateWslibDiagnosticMessage(raw10062)
        )

        assertTrue(HautLibrarySeatAuthClient.isWslibNotYetOpenMessage(raw10079))
        assertTrue(HautLibrarySeatAuthClient.isWslibNotYetOpenMessage(raw10057))
        assertTrue(HautLibrarySeatAuthClient.isWslibNotYetOpenMessage("只能预约1天之内的时间(含当天)"))
        assertFalse(HautLibrarySeatAuthClient.isWslibNotYetOpenMessage("本座位已锁定 请稍后再试!"))

        assertTrue(HautLibrarySeatAuthClient.isWslibAlreadyBookedMessage(raw10079))
        assertTrue(HautLibrarySeatAuthClient.isWslibAlreadyBookedMessage("每个学生一个时间段只能预约一个座位"))
        assertFalse(HautLibrarySeatAuthClient.isWslibAlreadyBookedMessage("此时间段该座位已有预约"))
        assertTrue(HautLibrarySeatAuthClient.isWslibSeatOccupiedByOthersMessage("此时间段该座位已有预约", 404))
        assertTrue(HautLibrarySeatAuthClient.isWslibSeatLockedMessage("本座位已锁定 请稍后再试!", 1122))

        val targetCand5A = LibrarySeatItem(id = 618L, seatName = "05桌 A座", seatStatus = 2)
        val validRecord = LibrarySeatBookingRecord(
            bookingId = 9140001L,
            seatId = 618L,
            seatName = "四层西书库北区 05桌 A座",
            regionName = "四层西书库北区",
            buildingLayerRegionId = 13L,
            startDate = "2026-11-08 07:30:00",
            endDate = "2026-11-08 22:00:00",
            status = LibrarySeatBookingStatus.FULFILLED,
            createTime = "2026-11-08 07:00:01",
            signInTime = null,
            signOutTime = null,
            shotLeaveTime = null,
            longShortLeave = null,
            description = null
        )
        assertTrue(
            HautLibrarySeatAuthClient.isBookingRecordMatchingTarget(
                record = validRecord,
                targetDate = "2026-11-08",
                preferredAreaName = "四层西书库北区",
                candidateSeatNames = listOf("05桌 A座", "06桌 F座", "08桌 A座"),
                candidatePoolIds = setOf(618L, 659L, 621L),
                specificSeat = targetCand5A,
                expectedBookingId = 9140001L
            )
        )

        // Wrong seat (01桌 B座 seatId=610) must never match
        val wrongSeatRecord = validRecord.copy(
            bookingId = 9140049L,
            seatId = 610L,
            seatName = "四层西书库北区 01桌 B座"
        )
        assertFalse(
            HautLibrarySeatAuthClient.isBookingRecordMatchingTarget(
                record = wrongSeatRecord,
                targetDate = "2026-11-08",
                preferredAreaName = "四层西书库北区",
                candidateSeatNames = listOf("05桌 A座", "06桌 F座", "08桌 A座"),
                candidatePoolIds = setOf(618L, 659L, 621L)
            )
        )

        // Wrong date (2026-11-07) must never match
        val wrongDateRecord = validRecord.copy(
            startDate = "2026-11-07 07:30:00",
            endDate = "2026-11-07 22:00:00"
        )
        assertFalse(
            HautLibrarySeatAuthClient.isBookingRecordMatchingTarget(
                record = wrongDateRecord,
                targetDate = "2026-11-08",
                preferredAreaName = "四层西书库北区",
                candidateSeatNames = listOf("05桌 A座", "06桌 F座", "08桌 A座")
            )
        )

        // Same date and same seat, but different time slot (14:00-18:00 vs 07:30-22:00) must never match
        val wrongTimeSlotRecord = validRecord.copy(
            startDate = "2026-11-08 14:00:00",
            endDate = "2026-11-08 18:00:00"
        )
        assertFalse(
            HautLibrarySeatAuthClient.isBookingRecordMatchingTarget(
                record = wrongTimeSlotRecord,
                targetDate = "2026-11-08",
                preferredAreaName = "四层西书库北区",
                candidateSeatNames = listOf("05桌 A座"),
                expectedStartFull = "2026-11-08 07:30:00",
                expectedEndFull = "2026-11-08 22:00:00"
            )
        )

        // Missing region info with same-named seat (05桌 A座) or different region prefix (三层) must never match
        val missingRegionRecord = validRecord.copy(
            seatName = "05桌 A座",
            regionName = "",
            buildingLayerRegionId = null
        )
        assertFalse(
            HautLibrarySeatAuthClient.isBookingRecordMatchingTarget(
                record = missingRegionRecord,
                targetDate = "2026-11-08",
                preferredAreaName = "四层西书库北区",
                candidateSeatNames = listOf("05桌 A座")
            )
        )
        val otherFloorSeatRecord = validRecord.copy(
            seatName = "三层西书库北区 05桌 A座",
            regionName = "",
            buildingLayerRegionId = null
        )
        assertFalse(
            HautLibrarySeatAuthClient.isBookingRecordMatchingTarget(
                record = otherFloorSeatRecord,
                targetDate = "2026-11-08",
                preferredAreaName = "四层西书库北区",
                candidateSeatNames = listOf("05桌 A座")
            )
        )

        // Historical candidate filter must constrain region first and reject same-named seat from another floor
        assertTrue(
            HautLibrarySeatAuthClient.isHistoricalRecordMatchingCandidate(
                record = validRecord,
                preferredAreaName = "四层西书库北区",
                candidateSeatNames = listOf("05桌 A座"),
                expectedRegionId = 13L
            )
        )
        assertFalse(
            HautLibrarySeatAuthClient.isHistoricalRecordMatchingCandidate(
                record = validRecord.copy(
                    seatId = 351L,
                    seatName = "三层西书库北区 05桌 A座",
                    regionName = "三层西书库北区",
                    buildingLayerRegionId = 9L
                ),
                preferredAreaName = "四层西书库北区",
                candidateSeatNames = listOf("05桌 A座"),
                expectedRegionId = 13L
            )
        )

        // Slot window resolution prioritizes explicit user slotWindow (14:00-18:00) over school open hours (07:30-22:00)
        assertEquals(
            "2026-11-08 14:00:00" to "2026-11-08 18:00:00",
            HautLibrarySeatAuthClient.resolveTargetSlotWindowBounds(
                targetDate = "2026-11-08",
                slotWindow = "14:00-18:00",
                fallbackStartFull = "2026-11-08 07:30:00",
                fallbackEndFull = "2026-11-08 22:00:00"
            )
        )

        // Scoped cloud auth metadata cache isolates by server URL, JWT account sub, and studentNo
        CampusCloudOidcHelper.clearScopedAuthMetadataForTest()
        val jwtUserA = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1c2VyLWEifQ.sigA"
        val jwtUserB = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1c2VyLWIifQ.sigB"
        CampusCloudOidcHelper.recordScopedAuthMetadata(
            cloudBaseUrl = "https://campus.yellowpeachxgp.com",
            accessToken = jwtUserA,
            schoolId = "haut",
            studentNo = "231040100111",
            authVersion = 2,
            bindingId = "bind-a-111",
            consentId = "con-a-1"
        )
        CampusCloudOidcHelper.recordScopedAuthMetadata(
            cloudBaseUrl = "https://campus.yellowpeachxgp.com",
            accessToken = jwtUserA,
            schoolId = "haut",
            studentNo = "231040100222",
            authVersion = 2,
            bindingId = "bind-a-222",
            consentId = "con-a-1"
        )
        assertEquals(
            "bind-a-111",
            CampusCloudOidcHelper.resolveScopedAuthMetadata(
                "https://campus.yellowpeachxgp.com",
                jwtUserA,
                "haut",
                "231040100111"
            )?.bindingId
        )
        assertEquals(
            "bind-a-222",
            CampusCloudOidcHelper.resolveScopedAuthMetadata(
                "https://campus.yellowpeachxgp.com",
                jwtUserA,
                "haut",
                "231040100222"
            )?.bindingId
        )
        // Wildcard lookup when multiple bindings exist under the same user+school must not guess bindingId
        assertEquals(
            null,
            CampusCloudOidcHelper.resolveScopedAuthMetadata(
                "https://campus.yellowpeachxgp.com",
                jwtUserA,
                "haut",
                null
            )?.bindingId
        )
        // Different user on the same server is completely isolated
        assertEquals(
            null,
            CampusCloudOidcHelper.resolveScopedAuthMetadata(
                "https://campus.yellowpeachxgp.com",
                jwtUserB,
                "haut",
                "231040100111"
            )
        )
    }

    @Test
    fun localWipePreservesOtherAccountsAndRetriesAfterWriteFailure() {
        val helper = CampusCloudOidcHelper
        helper.clearScopedAuthMetadataForTest()
        val base = "https://cloud.example.test"
        fun synthetic(subject: String): String {
            val payload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(JSONObject().put("sub", subject).toString().toByteArray())
            return "test.$payload.test"
        }
        val first = synthetic("first")
        val other = synthetic("first-other")
        for (account in listOf(first, other)) {
            helper.recordScopedAuthMetadata(base, account, "haut", "student", 2, "binding", "consent")
            helper.recordScopedPlanProvenance(base, account, "plan", "student", 2, "binding", "consent")
        }
        val blocker = authStorage.newFolder("haut_campus_cloud_auth_confirmations_v1.json.tmp")
        assertTrue(runCatching { helper.wipeLocalAuthForAccount(authStorage.root, base, "first") }.isFailure)
        assertNotNull(helper.resolveScopedPlanProvenance(base, first, "plan"))
        assertTrue(blocker.delete())
        helper.wipeLocalAuthForAccount(authStorage.root, base, "first")
        helper.wipeLocalAuthForAccount(authStorage.root, base, "first")
        repeat(2) {
            assertEquals(null, helper.resolveScopedAuthMetadata(base, first, "haut", "student"))
            assertEquals(null, helper.resolveScopedPlanProvenance(base, first, "plan"))
            assertNotNull(helper.resolveScopedAuthMetadata(base, other, "haut", "student"))
            assertNotNull(helper.resolveScopedPlanProvenance(base, other, "plan"))
            helper.simulateAppRestartKeepPersistedAuthForTest()
        }
    }

    @Test
    fun unreadableSharedAuthStoreCannotBeReportedAsWipedOrRewritten() {
        val helper = CampusCloudOidcHelper
        helper.clearScopedAuthMetadataForTest()
        val file = File(authStorage.root, "haut_campus_cloud_auth_confirmations_v1.json")
        val damaged = """{"confirmed_auth":{"other":{}},"confirmed_plans":{},"sha256":"damaged"}"""
        file.writeText(damaged)
        assertTrue(runCatching {
            helper.wipeLocalAuthForAccount(authStorage.root, "https://cloud.example.test", "first")
        }.isFailure)
        assertEquals(damaged, file.readText())
    }

    @Test
    fun `persistedAuthConfirmation survives app restart for reauthorized v2 binding and plan`() {
        CampusCloudOidcHelper.clearScopedAuthMetadataForTest()
        val payloadA = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"user_restart_v2"}""".toByteArray())
        val jwtUser = "eyJhbGciOiJIUzI1NiJ9.$payloadA.sig"
        val baseUrl = "https://campus.yellowpeachxgp.com"

        CampusCloudOidcHelper.recordScopedAuthMetadata(
            cloudBaseUrl = baseUrl,
            accessToken = jwtUser,
            schoolId = "haut",
            studentNo = "231040100111",
            authVersion = 2,
            bindingId = "bind_reauth_v2",
            consentId = "consent_reauth_v2",
            confirmedByClientAction = true
        )
        CampusCloudOidcHelper.recordScopedPlanProvenance(
            cloudBaseUrl = baseUrl,
            accessToken = jwtUser,
            planId = "plan_reauth_v2",
            studentNo = "231040100111",
            authVersion = 2,
            bindingId = "bind_reauth_v2",
            consentId = "consent_reauth_v2"
        )

        // Simulate app restart: clear in-memory caches and reload from persisted store
        CampusCloudOidcHelper.simulateAppRestartKeepPersistedAuthForTest()

        val restoredMeta = CampusCloudOidcHelper.resolveScopedAuthMetadata(
            cloudBaseUrl = baseUrl,
            accessToken = jwtUser,
            schoolId = "haut",
            studentNo = "231040100111"
        )
        assertTrue(restoredMeta != null && restoredMeta.confirmedByClientAction)
        assertEquals(2, restoredMeta?.authVersion)
        assertEquals("bind_reauth_v2", restoredMeta?.bindingId)
        assertEquals("consent_reauth_v2", restoredMeta?.consentId)

        val restoredPlanProv = CampusCloudOidcHelper.resolveScopedPlanProvenance(
            cloudBaseUrl = baseUrl,
            accessToken = jwtUser,
            planId = "plan_reauth_v2"
        )
        assertEquals(2, restoredPlanProv?.authVersion)
        assertEquals("bind_reauth_v2", restoredPlanProv?.bindingId)
        assertEquals("consent_reauth_v2", restoredPlanProv?.consentId)

        // Legacy plan without its own provenance must NOT inherit binding-level confirmation
        val unconfirmedLegacyPlanProv = CampusCloudOidcHelper.resolveScopedPlanProvenance(
            cloudBaseUrl = baseUrl,
            accessToken = jwtUser,
            planId = "plan_legacy_no_prov"
        )
        assertEquals(null, unconfirmedLegacyPlanProv)
    }

    @Test
    fun `threeAxisResult separates delegationStoppedSchoolConfirmed from active confirmed and fails closed on persistence error`() {
        val stoppedConfirmed = AutomatedSeatBookingResult(
            confirmed = false,
            bookingId = "99887766",
            seatTitle = "05桌 A座",
            evidenceSha256 = "sha_evidence_99887766",
            diagnosticMessage = "委托已停止，但学校预约已成功",
            outcomeState = "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
            userIntentState = "REVOKED",
            externalExecutionState = "SCHOOL_CONFIRMED",
            schoolCancellationState = "MANUAL_ACTION_REQUIRED",
            billingState = "HELD_PENDING_REVIEW"
        )
        assertEquals(false, stoppedConfirmed.confirmed)
        assertEquals(true, stoppedConfirmed.isSchoolConfirmed)
        assertEquals(true, stoppedConfirmed.isDelegationStopped)
        assertEquals(false, stoppedConfirmed.isResultUnknown)
        assertEquals("HELD_PENDING_REVIEW", stoppedConfirmed.billingState)
        assertEquals("MANUAL_ACTION_REQUIRED", stoppedConfirmed.schoolCancellationState)

        // Fail-closed persistence check: if disk write fails, in-memory confirmation must be rolled back
        val tmpDir = authStorage.newFolder("auth_store_fail_closed")
        val blockerFile = java.io.File(tmpDir, "not_a_directory")
        blockerFile.writeText("x")
        CampusCloudOidcHelper.configurePersistentAuthStoreFileForTest(
            java.io.File(blockerFile, "impossible_store.json")
        )
        val payloadB = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"user_fail_closed"}""".toByteArray())
        val jwtFailUser = "eyJhbGciOiJIUzI1NiJ9.$payloadB.sig"
        var threwOnPersistFail = false
        try {
            CampusCloudOidcHelper.recordScopedAuthMetadata(
                cloudBaseUrl = "https://campus.yellowpeachxgp.com",
                accessToken = jwtFailUser,
                schoolId = "haut",
                studentNo = "231040100999",
                authVersion = 2,
                bindingId = "bind_fail",
                consentId = "consent_fail",
                confirmedByClientAction = true
            )
        } catch (_: IllegalStateException) {
            threwOnPersistFail = true
        } finally {
            CampusCloudOidcHelper.configurePersistentAuthStorageDir(
                authStorage.newFolder("auth_store_restored")
            )
        }
        assertTrue(threwOnPersistFail)
        assertEquals(
            null,
            CampusCloudOidcHelper.resolveScopedAuthMetadata(
                cloudBaseUrl = "https://campus.yellowpeachxgp.com",
                accessToken = jwtFailUser,
                schoolId = "haut",
                studentNo = "231040100999"
            )
        )
    }

    @Test
    fun `executeNow normalization downgrades incomplete confirmations to RESULT_UNKNOWN and cancel check rejects delegation-only CANCELLED`() {
        // 1. Incomplete execute-now payload (state=CONFIRMED, external_execution_state=SCHOOL_CONFIRMED, but missing school_reservation / booking_id / evidence)
        val incompleteActiveRaw = """
            {
              "ok": true,
              "data": {
                "job": {
                  "id": "job_incomplete_01",
                  "state": "CONFIRMED",
                  "display_status": "SCHOOL_CONFIRMED",
                  "user_intent_state": "ACTIVE",
                  "external_execution_state": "SCHOOL_CONFIRMED"
                }
              }
            }
        """.trimIndent()
        val incompleteRes = CampusCloudOidcHelper.parseExecuteNowBookingResult("job_incomplete_01", incompleteActiveRaw)
        assertFalse("Incomplete confirmation must never be confirmed", incompleteRes.confirmed)
        assertFalse("Incomplete confirmation must never be isSchoolConfirmed", incompleteRes.isSchoolConfirmed)
        assertTrue("Incomplete confirmation must be isResultUnknown", incompleteRes.isResultUnknown)
        assertEquals("RESULT_UNKNOWN", incompleteRes.outcomeState)
        assertEquals("RESULT_UNKNOWN", incompleteRes.externalExecutionState)
        assertEquals("HELD_PENDING_REVIEW", incompleteRes.billingState)
        assertEquals("", incompleteRes.bookingId)

        // 2. Incomplete post-revocation payload (DELEGATION_STOPPED_SCHOOL_CONFIRMED without real booking_id/evidence)
        val incompleteStoppedRaw = """
            {
              "ok": true,
              "data": {
                "job": {
                  "id": "job_incomplete_02",
                  "state": "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                  "user_intent_state": "REVOKED",
                  "external_execution_state": "SCHOOL_CONFIRMED"
                },
                "school_reservation": {
                  "external_booking_id": "",
                  "seat_alias": "05桌 A座",
                  "region_alias": "五层中区"
                }
              }
            }
        """.trimIndent()
        val incompleteStoppedRes = CampusCloudOidcHelper.parseExecuteNowBookingResult("job_incomplete_02", incompleteStoppedRaw)
        assertFalse(incompleteStoppedRes.isSchoolConfirmed)
        assertTrue(incompleteStoppedRes.isResultUnknown)
        assertTrue(incompleteStoppedRes.isDelegationStopped)
        assertEquals("DELEGATION_STOPPED_RESULT_UNKNOWN", incompleteStoppedRes.outcomeState)
        assertEquals("RESULT_UNKNOWN", incompleteStoppedRes.externalExecutionState)

        // 3. Complete execute-now confirmation succeeds cleanly
        val completeRaw = """
            {
              "ok": true,
              "data": {
                "job": {
                  "id": "job_complete_03",
                  "state": "CONFIRMED",
                  "user_intent_state": "ACTIVE",
                  "external_execution_state": "SCHOOL_CONFIRMED"
                },
                "school_reservation": {
                  "external_booking_id": "88776655",
                  "seat_alias": "05桌 A座",
                  "region_alias": "五层中区",
                  "evidence_sha256": "deadbeef1234567890"
                }
              }
            }
        """.trimIndent()
        val completeRes = CampusCloudOidcHelper.parseExecuteNowBookingResult("job_complete_03", completeRaw)
        assertTrue(completeRes.confirmed)
        assertTrue(completeRes.isSchoolConfirmed)
        assertFalse(completeRes.isResultUnknown)
        assertEquals("CONFIRMED", completeRes.outcomeState)
        assertEquals("88776655", completeRes.bookingId)

        // 4. Seat cancellation must NEVER treat delegation-only state="CANCELLED" as school seat cancelled!
        val delegationOnlyCancelRaw = """
            {
              "ok": true,
              "data": {
                "job": {
                  "id": "job_delegation_stopped",
                  "state": "CANCELLED",
                  "school_cancellation_state": "NOT_REQUESTED"
                },
                "live_cancel": null
              }
            }
        """.trimIndent()
        assertFalse(CampusCloudOidcHelper.isCloudSeatCancelConfirmed(delegationOnlyCancelRaw))

        val unknownCancelRaw = """
            {
              "ok": true,
              "data": {
                "job": {
                  "id": "job_cancel_unknown",
                  "state": "CANCEL_RESULT_UNKNOWN",
                  "school_cancellation_state": "CANCEL_RESULT_UNKNOWN"
                },
                "live_cancel": {
                  "cancelled": false,
                  "outcome": "CANCEL_RESULT_UNKNOWN",
                  "school_cancellation_state": "CANCEL_RESULT_UNKNOWN"
                }
              }
            }
        """.trimIndent()
        assertFalse(CampusCloudOidcHelper.isCloudSeatCancelConfirmed(unknownCancelRaw))

        val verifiedSchoolCancelRaw = """
            {
              "ok": true,
              "data": {
                "job": {
                  "id": "job_cancel_verified",
                  "state": "SCHOOL_CANCELLED",
                  "school_cancellation_state": "SCHOOL_CANCELLED"
                },
                "live_cancel": {
                  "cancelled": true,
                  "outcome": "SCHOOL_CANCELLED",
                  "school_cancellation_state": "SCHOOL_CANCELLED"
                }
              }
            }
        """.trimIndent()
        assertTrue(CampusCloudOidcHelper.isCloudSeatCancelConfirmed(verifiedSchoolCancelRaw))
    }

    @Test
    fun `moments snapshot parser preserves server owner role across devices and scrubs legacy private-prefix cached comments`() {
        val legacyCachedJson = """
            {
              "updated_at": "2026-11-10T00:00:00Z",
              "posts": [
                {
                  "id": "mp_cross_device_owner",
                  "type": "LOST",
                  "title": "遗失黑色充电宝",
                  "category": "数码",
                  "campus": "莲花街校区",
                  "location": "图书馆五楼",
                  "description": "Anker 磁吸款",
                  "contact": "wx_owner_01",
                  "contact_visibility": "ON_REQUEST",
                  "is_owner": true,
                  "can_manage": true,
                  "is_legacy_unowned": false,
                  "viewer_role": "OWNER",
                  "comments": [
                    {
                      "id": "mc_legacy_priv",
                      "author_name": "旧客户端",
                      "content": "【私密联系发起人】我的手机号 13800001111",
                      "contact_hint": "13800001111"
                    },
                    {
                      "id": "mc_public_ok",
                      "author_name": "热心同学",
                      "content": "已送到五楼服务台",
                      "contact_hint": ""
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val snap = CampusCloudOidcHelper.parseMomentsSnapshotJsonString(legacyCachedJson)
        assertNotNull(snap)
        val post = snap!!.posts.single()
        assertTrue(post.isOwner)
        assertTrue(post.canManage)
        assertFalse(post.isLegacyUnowned)
        assertEquals("OWNER", post.viewerRole)
        assertEquals(1, post.comments.size)
        assertEquals("已送到五楼服务台", post.comments.single().content)

        val reencoded = CampusCloudOidcHelper.encodeMomentsSnapshotJsonString(snap)
        assertFalse(reencoded.contains("【私密联系发起人】"))
        assertFalse(reencoded.contains("13800001111"))
    }

    @Test
    fun `seat cancellation readback requires explicit CANCELLED or SIGNED_OUT terminal for exact bookingId and rejects UNKNOWN DEFAULTED intermediate or other IDs`() {
        val emptyCur = """{"code":200,"data":null}"""
        val emptyInProg = """{"code":200,"total":0,"rows":[]}"""

        // 1. UNKNOWN (0 / "" / 99), DEFAULTED (7), intermediate ("取消处理中"), failure ("取消失败"), contradictions MUST ALL throw
        val rejectedRows = listOf(
            """{"id":"99887766","bookingStatus":0,"bookingStatusName":"未知状态"}""",
            """{"id":"99887766","bookingStatus":"","bookingStatusName":"已取消"}""",
            """{"id":"99887766","bookingStatus":7,"bookingStatusName":"已违约"}""",
            """{"id":"99887766","bookingStatus":5,"bookingStatusName":"取消处理中"}""",
            """{"id":"99887766","bookingStatus":5,"bookingStatusName":"取消失败"}""",
            """{"id":"99887766","bookingStatus":6,"bookingStatusName":"签退处理中"}""",
            """{"id":"99887766","bookingStatus":5,"bookingStatusName":"已签退"}""",
            """{"id":"99887766","bookingStatus":1,"bookingStatusName":"已取消"}""",
            """{"id":"99887766","bookingStatus":99,"bookingStatusName":""}"""
        )
        for (badRow in rejectedRows) {
            val hist = """{"code":200,"total":1,"rows":[$badRow]}"""
            val res = runCatching {
                HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadback(
                    resolvedId = "99887766",
                    curBody = emptyCur,
                    inProgBody = emptyInProg,
                    histBody = hist,
                    lastMsg = "测试"
                )
            }
            assertTrue("Must reject non-terminal/contradictory row: $badRow", res.isFailure)
        }

        // 2. Another booking ID cancelled (11112222) while target 99887766 is absent MUST throw
        val otherBookingHist = """{"code":200,"total":1,"rows":[{"id":"11112222","bookingStatus":5,"bookingStatusName":"已取消"}]}"""
        assertTrue(
            runCatching {
                HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadback(
                    resolvedId = "99887766",
                    curBody = emptyCur,
                    inProgBody = emptyInProg,
                    histBody = otherBookingHist
                )
            }.isFailure
        )

        // 3. Explicit CANCELLED (5) and SIGNED_OUT (6) for exact 99887766 succeed
        val confirmedCancelledHist = """{"code":200,"total":1,"rows":[{"id":"99887766","bookingStatus":5,"bookingStatusName":"已取消"}]}"""
        val msgCancel = HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadback(
            resolvedId = "99887766",
            curBody = emptyCur,
            inProgBody = """{"code":200,"total":1,"rows":[{"id":"99887766","bookingStatus":5,"bookingStatusName":"已取消"}]}""",
            histBody = confirmedCancelledHist
        )
        assertTrue(msgCancel.contains("99887766"))

        val confirmedSignedOutHist = """{"code":200,"total":1,"rows":[{"id":"99887766","bookingStatus":6,"bookingStatusName":"已签退"}]}"""
        val msgSignOut = HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadback(
            resolvedId = "99887766",
            curBody = emptyCur,
            inProgBody = emptyInProg,
            histBody = confirmedSignedOutHist
        )
        assertTrue(msgSignOut.contains("99887766"))
    }

    @Test
    fun `viewer reset sanitization re-masks unlocked ON_REQUEST contacts while keeping truly public contacts`() {
        val accountASnapJson = """
            {
              "updated_at": "2026-11-10T01:00:00Z",
              "posts": [
                {
                  "id": "mp_protected_unlocked_for_a",
                  "type": "LOST",
                  "title": "受保护联系方式失物帖",
                  "category": "证件",
                  "campus": "莲花街校区",
                  "location": "图书馆三楼",
                  "description": "卡套内有饭卡",
                  "contact": "微信: secret_approved_for_A",
                  "contact_visibility": "ON_REQUEST",
                  "has_protected_contact": false,
                  "is_owner": false,
                  "can_manage": false,
                  "viewer_role": "AUTHENTICATED",
                  "comments": []
                },
                {
                  "id": "mp_public_normal",
                  "type": "FOUND",
                  "title": "公开联系方式招领帖",
                  "category": "水杯雨伞",
                  "campus": "莲花街校区",
                  "location": "一餐",
                  "description": "黑色保温杯",
                  "contact": "QQ: 88889999",
                  "contact_visibility": "PUBLIC",
                  "has_protected_contact": false,
                  "is_owner": true,
                  "can_manage": true,
                  "viewer_role": "OWNER",
                  "comments": []
                }
              ]
            }
        """.trimIndent()
        val parsedForA = CampusCloudOidcHelper.parseMomentsSnapshotJsonString(accountASnapJson)!!
        assertTrue(parsedForA.posts[0].canViewerReadRealContact)
        assertEquals("微信: secret_approved_for_A", parsedForA.posts[0].contact)

        val scrubbed = CampusCloudOidcHelper.sanitizeMomentsSnapshotForViewerReset(parsedForA)
        val protectedAfterReset = scrubbed.posts.first { it.id == "mp_protected_unlocked_for_a" }
        val publicAfterReset = scrubbed.posts.first { it.id == "mp_public_normal" }

        assertEquals("需发起联系/认领申请后查看", protectedAfterReset.contact)
        assertTrue(protectedAfterReset.hasProtectedContact)
        assertFalse(protectedAfterReset.canViewerReadRealContact)

        assertEquals("QQ: 88889999", publicAfterReset.contact)
        assertTrue(publicAfterReset.canViewerReadRealContact)
        assertFalse(publicAfterReset.isOwner)
        assertFalse(publicAfterReset.canManage)
        assertEquals("GUEST", publicAfterReset.viewerRole)

        val persistedJson = CampusCloudOidcHelper.encodeMomentsSnapshotJsonString(scrubbed)
        assertFalse(persistedJson.contains("secret_approved_for_A"))
    }

    @Test
    fun `paginated seat cancellation readback handles total over 20 on page 1, later pages, missing target, pagination failure, and duplicate or contradictory rows`() {
        val emptyCur = """{"code":200,"data":null}"""
        val emptyInProg = """{"code":200,"total":0,"rows":[]}"""

        fun buildRow(id: Long, status: Int = 6, statusName: String = "已签退"): String =
            """{"id":"$id","bookingStatus":$status,"bookingStatusName":"$statusName"}"""

        // 1. >20 historical records (total=65, pageSize=20) with target 99887766 on page 1 -> succeeds in 1 page request!
        val page1WithTargetAnd19Others = (
            listOf(buildRow(99887766L, status = 5, statusName = "已取消")) +
                (1L..19L).map { buildRow(80000000L + it) }
            ).joinToString(",")
        var pageFetchCallsCase1 = 0
        val resPage1Hit = HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
            resolvedId = "99887766",
            curBody = emptyCur,
            inProgBody = emptyInProg,
            pageSize = 20,
            maxPages = 5
        ) { pageNum, _ ->
            pageFetchCallsCase1++
            assertEquals(1, pageNum)
            """{"code":200,"total":65,"rows":[$page1WithTargetAnd19Others]}"""
        }
        assertTrue(resPage1Hit.contains("99887766"))
        assertEquals(1, pageFetchCallsCase1)

        // 2. >20 historical records (total=45, pageSize=20) with target 99887766 on page 3 -> does NOT confirm on page 1/2, confirms on page 3!
        val page1TwentyOthers = (1L..20L).joinToString(",") { buildRow(70000000L + it) }
        val page2TwentyOthers = (21L..40L).joinToString(",") { buildRow(70000000L + it) }
        val page3FiveWithTarget = (
            (41L..44L).map { buildRow(70000000L + it) } +
                listOf(buildRow(99887766L, status = 6, statusName = "已签退"))
            ).joinToString(",")
        val fetchedPagesCase2 = mutableListOf<Int>()
        val resPage3Hit = HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
            resolvedId = "99887766",
            curBody = emptyCur,
            inProgBody = emptyInProg,
            pageSize = 20,
            maxPages = 5
        ) { pageNum, _ ->
            fetchedPagesCase2 += pageNum
            when (pageNum) {
                1 -> """{"code":200,"total":45,"rows":[$page1TwentyOthers]}"""
                2 -> """{"code":200,"total":45,"rows":[$page2TwentyOthers]}"""
                3 -> """{"code":200,"total":45,"rows":[$page3FiveWithTarget]}"""
                else -> error("Unexpected page $pageNum")
            }
        }
        assertTrue(resPage3Hit.contains("99887766"))
        assertEquals(listOf(1, 2, 3), fetchedPagesCase2)

        // 3. Target does NOT exist across all pages (total=35 across 2 pages, or total=200 exceeding bounded maxPages=5) -> MUST fail!
        val page2FifteenOthers = (21L..35L).joinToString(",") { buildRow(70000000L + it) }
        val missingTargetRes = runCatching {
            HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
                resolvedId = "99887766",
                curBody = emptyCur,
                inProgBody = emptyInProg,
                pageSize = 20,
                maxPages = 5
            ) { pageNum, _ ->
                when (pageNum) {
                    1 -> """{"code":200,"total":35,"rows":[$page1TwentyOthers]}"""
                    2 -> """{"code":200,"total":35,"rows":[$page2FifteenOthers]}"""
                    else -> error("Should stop at page 2")
                }
            }
        }
        assertTrue("Target absent across all 35 rows must fail", missingTargetRes.isFailure)

        val missingBeyondBoundedPagesRes = runCatching {
            HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
                resolvedId = "99887766",
                curBody = emptyCur,
                inProgBody = emptyInProg,
                pageSize = 20,
                maxPages = 5
            ) { pageNum, _ ->
                val rows = (1L..20L).joinToString(",") { buildRow(60000000L + pageNum * 100L + it) }
                """{"code":200,"total":200,"rows":[$rows]}"""
            }
        }
        assertTrue("Target not found within bounded maxPages=5 must fail closed", missingBeyondBoundedPagesRes.isFailure)

        // 4. Pagination failures on page 2 (network exception, HTTP/code 500, empty rows before total, changing total) -> MUST ALL fail!
        assertTrue(
            runCatching {
                HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
                    resolvedId = "99887766",
                    curBody = emptyCur,
                    inProgBody = emptyInProg
                ) { pageNum, _ ->
                    if (pageNum == 1) """{"code":200,"total":45,"rows":[$page1TwentyOthers]}"""
                    else throw java.io.IOException("Socket timeout on page 2")
                }
            }.isFailure
        )
        assertTrue(
            runCatching {
                HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
                    resolvedId = "99887766",
                    curBody = emptyCur,
                    inProgBody = emptyInProg
                ) { pageNum, _ ->
                    if (pageNum == 1) """{"code":200,"total":45,"rows":[$page1TwentyOthers]}"""
                    else """{"code":500,"msg":"系统繁忙"}"""
                }
            }.isFailure
        )
        assertTrue(
            runCatching {
                HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
                    resolvedId = "99887766",
                    curBody = emptyCur,
                    inProgBody = emptyInProg
                ) { pageNum, _ ->
                    if (pageNum == 1) """{"code":200,"total":45,"rows":[$page1TwentyOthers]}"""
                    else """{"code":200,"total":45,"rows":[]}""" // premature empty page!
                }
            }.isFailure
        )

        // 5. Duplicate or contradictory records -> MUST ALL fail!
        // 5a: Same page has target first as CANCELLED(5) and later as FULFILLED(1) (guards against early-exit on first row!)
        val samePageContradictoryRows = (
            listOf(buildRow(99887766L, status = 5, statusName = "已取消")) +
                (1L..18L).map { buildRow(50000000L + it) } +
                listOf(buildRow(99887766L, status = 1, statusName = "待履约签到"))
            ).joinToString(",")
        assertTrue(
            runCatching {
                HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
                    resolvedId = "99887766",
                    curBody = emptyCur,
                    inProgBody = emptyInProg
                ) { _, _ -> """{"code":200,"total":60,"rows":[$samePageContradictoryRows]}""" }
            }.isFailure
        )

        // 5b: Same page has duplicate identical target ID rows
        val samePageDuplicateRows = listOf(
            buildRow(99887766L, status = 5, statusName = "已取消"),
            buildRow(99887766L, status = 5, statusName = "已取消")
        ).joinToString(",")
        assertTrue(
            runCatching {
                HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
                    resolvedId = "99887766",
                    curBody = emptyCur,
                    inProgBody = emptyInProg
                ) { _, _ -> """{"code":200,"total":2,"rows":[$samePageDuplicateRows]}""" }
            }.isFailure
        )

        // 5c: Cross-endpoint contradiction (inProgress says 5=已取消, history page 2 says 6=已签退 or 1=待履约签到)
        assertTrue(
            runCatching {
                HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
                    resolvedId = "99887766",
                    curBody = emptyCur,
                    inProgBody = """{"code":200,"total":1,"rows":[${buildRow(99887766L, 5, "已取消")}]}"""
                ) { pageNum, _ ->
                    if (pageNum == 1) """{"code":200,"total":25,"rows":[$page1TwentyOthers]}"""
                    else """{"code":200,"total":25,"rows":[${buildRow(70000091L)},${buildRow(70000092L)},${buildRow(70000093L)},${buildRow(70000094L)},${buildRow(99887766L, 6, "已签退")}]}"""
                }
            }.isFailure
        )

        // 5d: Cross-page duplicate row ID during pagination
        assertTrue(
            runCatching {
                HautLibrarySeatAuthClient.verifyAuthoritativeSeatCancellationReadbackPaginated(
                    resolvedId = "99887766",
                    curBody = emptyCur,
                    inProgBody = emptyInProg
                ) { pageNum, _ ->
                    if (pageNum == 1) """{"code":200,"total":22,"rows":[$page1TwentyOthers]}"""
                    else """{"code":200,"total":22,"rows":[${buildRow(70000020L)},${buildRow(99887766L, 5, "已取消")}]}"""
                }
            }.isFailure
        )
    }

    @Test
    fun `parseCampusContentJson migrates legacy 8号教学楼 Computer Service Club venue and parses official_channels`() {
        val legacyCloudPayload = """
            {
              "school_id": "haut",
              "version": 3,
              "updated_at": "2026-11-10T00:00:00Z",
              "official_channels": {
                "user_feedback_qq_group": "987654321",
                "user_feedback_channel_url": "https://pd.qq.com/s/dayinschool",
                "wechat_official_account_name": "",
                "wechat_official_account_status": "PENDING"
              },
              "clubs": [
                {
                  "id": "club_partner_computer_service",
                  "name": "计算机服务社",
                  "category": "TECH_INNOVATION",
                  "affiliated_unit": "信息科学与工程学院",
                  "activity_venue": "莲花街校区 8号教学楼",
                  "qq_group_number": "1043885481",
                  "enabled": true
                }
              ]
            }
        """.trimIndent()

        val catalog = CampusCloudOidcHelper.parseCampusContentJsonString(legacyCloudPayload)
        org.junit.Assert.assertNotNull(catalog)
        val compClub = catalog!!.clubs.single()
        assertEquals("莲花街校区 学生宿舍F01 W111", compClub.activityVenue)
        assertEquals("莲花街校区", compClub.campusName)
        assertEquals("学生宿舍F01", compClub.buildingName)
        assertEquals("W111", compClub.roomNumber)
        assertEquals("987654321", catalog.officialChannels.userFeedbackQqGroup)
        assertEquals("https://pd.qq.com/s/dayinschool", catalog.officialChannels.userFeedbackChannelUrl)
        assertEquals("PENDING", catalog.officialChannels.wechatOfficialAccountStatus)
    }

    @Test
    fun `Item 3, 6 & 7 - parent plan rollover check blocks stale FAILED job bypass, EXECUTING exposes STOP_IN_FLIGHT_DELEGATION, and legacy anti-lost tag omits owner rights`() {
        // Item #7: Legacy anti-lost tag JSON missing is_owner / can_manage MUST fail closed to false
        val legacyMomentsJson = """
            {
              "updated_at": "2026-11-10T03:00:00Z",
              "posts": [],
              "book_listings": [],
              "anti_lost_tags": [
                {
                  "id": "tag_old_1",
                  "tag_code": "HAUT-TAG-OLD001",
                  "item_name": "旧版缓存防丢牌",
                  "owner_name": "张三",
                  "owner_contact": "13800001111",
                  "status": "NORMAL"
                }
              ]
            }
        """.trimIndent()
        val parsedMoments = CampusCloudOidcHelper.parseMomentsSnapshotJsonString(legacyMomentsJson)!!
        val legacyTag = parsedMoments.antiLostTags.single()
        assertFalse("Missing is_owner must NOT grant ownership", legacyTag.isOwner)
        assertFalse("Missing can_manage must NOT grant management", legacyTag.canManage)
        val resetMoments = CampusCloudOidcHelper.sanitizeMomentsSnapshotForViewerReset(parsedMoments)
        assertTrue("Viewer reset must scrub cached antiLostTags", resetMoments.antiLostTags.isEmpty())

        // Item #6: UI action reachability across all states — EXECUTING/DISPATCH_INTENT MUST expose STOP_IN_FLIGHT_DELEGATION, distinct from CANCEL_SCHOOL_SEAT
        val execAction = CampusCloudOidcHelper.resolveBookingPlanActions(
            status = "EXECUTING",
            fireStatus = "DISPATCH_INTENT:att_01"
        )
        assertEquals(
            listOf(CampusCloudOidcHelper.BookingPlanPrimaryAction.STOP_IN_FLIGHT_DELEGATION),
            execAction.actions
        )
        assertEquals("停止委托", execAction.primaryButtonLabel)
        assertTrue(execAction.cautionCaption.orEmpty().contains("不代表学校已退座"))

        val confirmedAction = CampusCloudOidcHelper.resolveBookingPlanActions(
            status = "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
            hasExternalBookingId = true
        )
        assertEquals(
            listOf(CampusCloudOidcHelper.BookingPlanPrimaryAction.CANCEL_SCHOOL_SEAT),
            confirmedAction.actions
        )
        assertEquals("学校退座", confirmedAction.primaryButtonLabel)

        // Item #3: Old job_day1 is FAILED (returns 409 on cancel), while parent plan_multi_01 rolled over job_day2!
        // Case A: job_day2 is RESULT_UNKNOWN (in-flight/dispatched) -> MUST block engine switch even though job_day1 is FAILED!
        val checkBlockedUnknownChild = CampusCloudOidcHelper.coordinateStopCloudJobBeforeEngineSwitchDetailed(
            accessToken = "tok_test_valid",
            cloudJobId = "job_day1_failed",
            planId = "plan_local_01",
            targetLocalDate = "2026-11-21",
            cloudBaseUrl = "https://campus.yellowpeachxgp.com"
        ) { method, url, _, _, _ ->
            when {
                method == "POST" && url.endsWith("/reservation-jobs/job_day1_failed/cancel") ->
                    """{"ok":false,"error":{"code":"JOB_ALREADY_TERMINAL","message":"Job is FAILED"}}"""
                method == "DELETE" && url.endsWith("/reservation-plans/plan_multi_01") ->
                    """{"ok":true,"data":{"plan_id":"plan_multi_01","enabled":false}}"""
                method == "POST" && url.endsWith("/reservation-jobs/job_day2_unknown/cancel") ->
                    """{"ok":false,"error":{"code":"JOB_ALREADY_TERMINAL","message":"Child job unknown"}}"""
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") ->
                    """
                    {
                      "ok": true,
                      "data": {
                        "reservation_plans": [
                          { "id": "plan_multi_01", "enabled": false, "user_intent_state": "STOP_REQUESTED", "target_local_date": "2026-11-21" }
                        ],
                        "reservation_jobs": [
                          { "id": "job_day1_failed", "plan_id": "plan_multi_01", "booking_local_date": "2026-11-20", "state": "FAILED", "external_execution_state": "SCHOOL_REJECTED" },
                          { "id": "job_day2_unknown", "plan_id": "plan_multi_01", "booking_local_date": "2026-11-21", "state": "RESULT_UNKNOWN", "user_intent_state": "STOP_REQUESTED", "external_execution_state": "RESULT_UNKNOWN" }
                        ]
                      }
                    }
                    """.trimIndent()
                else -> """{"ok":true,"data":{}}"""
            }
        }
        assertEquals(
            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_DISPATCHED_OR_UNKNOWN,
            checkBlockedUnknownChild.outcome
        )

        // Case B: Old job_day1 is EXPIRED, parent plan_multi_01 STILL has enabled=true (DELETE failed to disable parent plan) -> MUST block!
        val checkBlockedParentStillEnabled = CampusCloudOidcHelper.coordinateStopCloudJobBeforeEngineSwitchDetailed(
            accessToken = "tok_test_valid",
            cloudJobId = "job_day1_expired",
            planId = "plan_local_02",
            targetLocalDate = "2026-11-21",
            cloudBaseUrl = "https://campus.yellowpeachxgp.com"
        ) { method, url, _, _, _ ->
            when {
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") ->
                    """
                    {
                      "ok": true,
                      "data": {
                        "reservation_plans": [
                          { "id": "plan_multi_01", "enabled": true, "user_intent_state": "ACTIVE", "target_local_date": "2026-11-22" }
                        ],
                        "reservation_jobs": [
                          { "id": "job_day1_expired", "plan_id": "plan_multi_01", "booking_local_date": "2026-11-20", "state": "EXPIRED", "external_execution_state": "NOT_DISPATCHED" },
                          { "id": "job_day3_armed", "plan_id": "plan_multi_01", "booking_local_date": "2026-11-22", "state": "ARMED", "external_execution_state": "NOT_DISPATCHED" }
                        ]
                      }
                    }
                    """.trimIndent()
                else -> """{"ok":false,"error":{"code":"INTERNAL_ERROR","message":"timeout"}}"""
            }
        }
        assertEquals(
            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
            checkBlockedParentStillEnabled.outcome
        )

        // Case C: Old job_day1 is FAILED, parent plan_multi_01 disabled AND rolled-over job_day2 cancelled -> SAFE_TO_SWITCH_STOPPED!
        var planDeleted = false
        var childCancelled = false
        val checkSafeAfterStoppingRolledChild = CampusCloudOidcHelper.coordinateStopCloudJobBeforeEngineSwitchDetailed(
            accessToken = "tok_test_valid",
            cloudJobId = "job_day1_failed",
            planId = "plan_local_03",
            targetLocalDate = "2026-11-21",
            cloudBaseUrl = "https://campus.yellowpeachxgp.com"
        ) { method, url, _, _, _ ->
            when {
                method == "DELETE" && url.endsWith("/reservation-plans/plan_multi_01") -> {
                    planDeleted = true
                    """{"ok":true,"data":{"plan_id":"plan_multi_01","enabled":false}}"""
                }
                method == "POST" && url.endsWith("/reservation-jobs/job_day2_armed/cancel") -> {
                    childCancelled = true
                    """{"ok":true,"data":{"id":"job_day2_armed","state":"CANCELLED"}}"""
                }
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") -> {
                    val en = !planDeleted
                    val childState = if (planDeleted || childCancelled) "CANCELLED" else "ARMED"
                    """
                    {
                      "ok": true,
                      "data": {
                        "reservation_plans": [
                          { "id": "plan_multi_01", "enabled": $en, "user_intent_state": "${if (en) "ACTIVE" else "STOP_REQUESTED"}", "target_local_date": "2026-11-22" }
                        ],
                        "reservation_jobs": [
                          { "id": "job_day1_failed", "plan_id": "plan_multi_01", "booking_local_date": "2026-11-20", "state": "FAILED", "external_execution_state": "SCHOOL_REJECTED" },
                          { "id": "job_day2_armed", "plan_id": "plan_multi_01", "booking_local_date": "2026-11-22", "state": "$childState", "external_execution_state": "NOT_DISPATCHED" }
                        ]
                      }
                    }
                    """.trimIndent()
                }
                else -> """{"ok":false,"error":{"code":"JOB_ALREADY_TERMINAL","message":"FAILED"}}"""
            }
        }
        assertEquals(
            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.SAFE_TO_SWITCH_STOPPED,
            checkSafeAfterStoppingRolledChild.outcome
        )
    }

    @Test
    fun coordinateStopCloudJobRejectsMalformedAndIncompleteSnapshots() {
        val malformedPayloads = listOf(
            // 1) ok:true but missing data
            """{"ok":true}""",
            // 2) ok:true but data is wrong type (array instead of object)
            """{"ok":true,"data":[]}""",
            // 3) ok:true but missing reservation_plans or reservation_jobs
            """{"ok":true,"data":{"reservation_plans":[]}}""",
            """{"ok":true,"data":{"reservation_jobs":[]}}""",
            """{"ok":true,"data":{"reservation_plans":{},"reservation_jobs":[]}}""",
            // 4) parent plan missing explicit boolean enabled (omitted or string "false")
            """{"ok":true,"data":{"reservation_plans":[{"id":"plan_m1","target_local_date":"2026-11-25"}],"reservation_jobs":[]}}""",
            """{"ok":true,"data":{"reservation_plans":[{"id":"plan_m1","enabled":"false","target_local_date":"2026-11-25"}],"reservation_jobs":[]}}""",
            // 5) job missing state field
            """{"ok":true,"data":{"reservation_plans":[{"id":"plan_m1","enabled":false}],"reservation_jobs":[{"id":"job_m1","plan_id":"plan_m1","booking_local_date":"2026-11-25"}]}}"""
        )

        for ((idx, payload) in malformedPayloads.withIndex()) {
            val res = CampusCloudOidcHelper.coordinateStopCloudJobBeforeEngineSwitchDetailed(
                accessToken = "tok_strict_schema",
                cloudJobId = "job_m1",
                planId = "plan_m1",
                targetLocalDate = "2026-11-25",
                cloudBaseUrl = "https://campus.yellowpeachxgp.com"
            ) { method, url, _, _, _ ->
                if (method == "GET" && url.endsWith("/api/v1/sync/snapshot")) payload
                else """{"ok":true,"data":{"plan_id":"plan_m1","enabled":false}}"""
            }
            assertEquals(
                "Malformed snapshot #$idx must fail closed",
                CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                res.outcome
            )
        }

        // 6) Matched parent plan present in first snapshot but OMITTED from final snapshot without authoritative NOT_FOUND -> fail closed!
        var snapCountParentOmitted = 0
        val omittedParentRes = CampusCloudOidcHelper.coordinateStopCloudJobBeforeEngineSwitchDetailed(
            accessToken = "tok_strict_schema",
            cloudJobId = "job_m1",
            planId = "plan_m1",
            targetLocalDate = "2026-11-25",
            cloudBaseUrl = "https://campus.yellowpeachxgp.com"
        ) { method, url, _, _, _ ->
            when {
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") -> {
                    snapCountParentOmitted += 1
                    if (snapCountParentOmitted == 1) {
                        """{"ok":true,"data":{"reservation_plans":[{"id":"plan_m1","enabled":true,"target_local_date":"2026-11-25"}],"reservation_jobs":[{"id":"job_m1","plan_id":"plan_m1","booking_local_date":"2026-11-25","state":"ARMED"}]}}"""
                    } else {
                        // Parent plan disappeared from final snapshot!
                        """{"ok":true,"data":{"reservation_plans":[],"reservation_jobs":[{"id":"job_m1","plan_id":"plan_m1","booking_local_date":"2026-11-25","state":"CANCELLED"}]}}"""
                    }
                }
                method == "DELETE" && url.endsWith("/reservation-plans/plan_m1") ->
                    """{"ok":true,"data":{"plan_id":"plan_m1","enabled":false}}"""
                else -> """{"ok":true,"data":{"id":"job_m1","state":"CANCELLED"}}"""
            }
        }
        assertEquals(
            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
            omittedParentRes.outcome
        )

        // 7) Matched child job present in first snapshot but OMITTED from final snapshot -> fail closed!
        var snapCountJobOmitted = 0
        val omittedJobRes = CampusCloudOidcHelper.coordinateStopCloudJobBeforeEngineSwitchDetailed(
            accessToken = "tok_strict_schema",
            cloudJobId = "job_m1",
            planId = "plan_m1",
            targetLocalDate = "2026-11-25",
            cloudBaseUrl = "https://campus.yellowpeachxgp.com"
        ) { method, url, _, _, _ ->
            when {
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") -> {
                    snapCountJobOmitted += 1
                    if (snapCountJobOmitted == 1) {
                        """{"ok":true,"data":{"reservation_plans":[{"id":"plan_m1","enabled":true,"target_local_date":"2026-11-25"}],"reservation_jobs":[{"id":"job_m1","plan_id":"plan_m1","booking_local_date":"2026-11-25","state":"ARMED"}]}}"""
                    } else {
                        """{"ok":true,"data":{"reservation_plans":[{"id":"plan_m1","enabled":false,"user_intent_state":"STOP_REQUESTED"}],"reservation_jobs":[]}}"""
                    }
                }
                method == "DELETE" && url.endsWith("/reservation-plans/plan_m1") ->
                    """{"ok":true,"data":{"plan_id":"plan_m1","enabled":false}}"""
                else -> """{"ok":true,"data":{"id":"job_m1","state":"CANCELLED"}}"""
            }
        }
        assertEquals(
            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
            omittedJobRes.outcome
        )

        // 8) normalizeCloudJobConfirmation preserves CANCEL_RESULT_UNKNOWN (never misreporting as DELEGATION_STOPPED_SCHOOL_CONFIRMED)
        val normUnknownCancel = CampusCloudOidcHelper.normalizeCloudJobConfirmation(
            jobId = "job_cancel_unk_1",
            job = org.json.JSONObject(
                """{"id":"job_cancel_unk_1","state":"CANCEL_RESULT_UNKNOWN","display_status":"CANCEL_RESULT_UNKNOWN","user_intent_state":"REVOKED","external_execution_state":"SCHOOL_CONFIRMED","school_cancellation_state":"CANCEL_RESULT_UNKNOWN"}"""
            ),
            sr = org.json.JSONObject(
                """{"external_booking_id":"88990011","seat_alias":"05桌 A座","region_alias":"五层中区","evidence_sha256":"abc123sha","official_status":"CANCEL_RESULT_UNKNOWN","school_cancellation_state":"CANCEL_RESULT_UNKNOWN"}"""
            )
        )
        assertEquals("CANCEL_RESULT_UNKNOWN", normUnknownCancel.state)
        assertEquals("CANCEL_RESULT_UNKNOWN", normUnknownCancel.displayStatus)
        assertEquals("CANCEL_RESULT_UNKNOWN", normUnknownCancel.schoolCancellationState)
    }

    @Test
    fun coordinateStopBlocksJobAbsentInSnapshotsButExecutingInDetailProbe() {
        // P1 #1 exact scenario:
        // 1) first GET /sync/snapshot returns plans=[], jobs=[]
        // 2) GET /reservation-jobs/job1 returns ok:true with state="EXECUTING", plan_id="plan1"
        // 3) DELETE /reservation-plans/plan1 returns ok:true, enabled=false
        // 4) second GET /sync/snapshot returns disabled plan1, jobs=[]
        // Parent plan stopping does NOT prove in-flight school write finished -> MUST NOT return SAFE_TO_SWITCH_STOPPED!
        var snapRound = 0
        val resExecutingOmittedInFinal = CampusCloudOidcHelper.coordinateStopCloudJobBeforeEngineSwitchDetailed(
            accessToken = "tok_probe_exec_p1",
            cloudJobId = "job1",
            planId = "",
            targetLocalDate = "2026-11-26",
            cloudBaseUrl = "https://campus.yellowpeachxgp.com"
        ) { method, url, _, _, _ ->
            when {
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") -> {
                    snapRound += 1
                    if (snapRound == 1) {
                        """{"ok":true,"data":{"reservation_plans":[],"reservation_jobs":[]}}"""
                    } else {
                        """{"ok":true,"data":{"reservation_plans":[{"id":"plan1","enabled":false,"user_intent_state":"STOP_REQUESTED","target_local_date":"2026-11-26"}],"reservation_jobs":[]}}"""
                    }
                }
                method == "GET" && url.endsWith("/api/v1/reservation-jobs/job1") ->
                    """{"ok":true,"data":{"id":"job1","plan_id":"plan1","booking_local_date":"2026-11-26","state":"EXECUTING","external_execution_state":"DISPATCH_INTENT","user_intent_state":"STOP_REQUESTED"}}"""
                method == "DELETE" && url.endsWith("/api/v1/reservation-plans/plan1") ->
                    """{"ok":true,"data":{"plan_id":"plan1","enabled":false}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-jobs/job1/cancel") ->
                    """{"ok":false,"error":{"code":"JOB_ALREADY_TERMINAL","message":"in flight"}}"""
                else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"not found"}}"""
            }
        }
        org.junit.Assert.assertNotEquals(
            "Probed EXECUTING job omitted from snapshots must NEVER return SAFE_TO_SWITCH_STOPPED",
            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.SAFE_TO_SWITCH_STOPPED,
            resExecutingOmittedInFinal.outcome
        )
        assertEquals(
            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_DISPATCHED_OR_UNKNOWN,
            resExecutingOmittedInFinal.outcome
        )

        // Also cover: follow-up GET /reservation-jobs/job1 fails/times out after initial probe saw EXECUTING -> still blocked!
        var probeCallCount = 0
        val resProbeDropOnFollowUp = CampusCloudOidcHelper.coordinateStopCloudJobBeforeEngineSwitchDetailed(
            accessToken = "tok_probe_exec_p1",
            cloudJobId = "job1",
            planId = "",
            targetLocalDate = "2026-11-26",
            cloudBaseUrl = "https://campus.yellowpeachxgp.com"
        ) { method, url, _, _, _ ->
            when {
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") ->
                    """{"ok":true,"data":{"reservation_plans":[{"id":"plan1","enabled":false,"user_intent_state":"STOP_REQUESTED","target_local_date":"2026-11-26"}],"reservation_jobs":[]}}"""
                method == "GET" && url.endsWith("/api/v1/reservation-jobs/job1") -> {
                    probeCallCount += 1
                    if (probeCallCount == 1) {
                        """{"ok":true,"data":{"id":"job1","plan_id":"plan1","booking_local_date":"2026-11-26","state":"RESULT_UNKNOWN","external_execution_state":"RESULT_UNKNOWN"}}"""
                    } else {
                        """{"ok":false,"error":{"code":"NOT_FOUND","message":"anomalous vanish"}}"""
                    }
                }
                method == "DELETE" && url.endsWith("/api/v1/reservation-plans/plan1") ->
                    """{"ok":true,"data":{"plan_id":"plan1","enabled":false}}"""
                else -> """{"ok":false,"error":{"code":"JOB_ALREADY_TERMINAL","message":"unknown"}}"""
            }
        }
        org.junit.Assert.assertNotEquals(
            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.SAFE_TO_SWITCH_STOPPED,
            resProbeDropOnFollowUp.outcome
        )
    }

    @Test
    fun issues9And16AndCloudSafety_momentsMultiTurnChatClubVenueAndLiveSecretGuard() {
        // 1) Cloud seat-booking live guard rejects blank/placeholder delegatedSecret before any network call
        val rejectedPlaceholder = CampusCloudOidcHelper.submitCloudHostedReservationPlanDetailed(
            accessToken = "tok_live_test",
            studentNo = "2024000001",
            delegatedSecret = "delegated_android_session",
            targetDate = "2026-11-16",
            targetExecuteAtIso = "07:00:00",
            preferredAreaName = "4楼北自习区",
            preferredSeatLabel = "012",
            planIdempotencyKey = "idem_guard_1",
            httpTransport = null
        )
        assertTrue(rejectedPlaceholder is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.RejectedPrePersist)
        assertFalse(
            CampusCloudOidcHelper.reconfirmSchoolBindingAndPlans(
                accessToken = "tok_live_test",
                studentNo = "2024000001",
                delegatedSecret = "delegated_android_session",
                httpTransport = null
            )
        )

        // 2) #9 Moments multi-turn contact request messages[] parsing + viewer reset scrub
        val reqJson = org.json.JSONObject(
            """
            {
              "id": "mcr_test_1",
              "post_id": "mp_1",
              "sender_user_id": "cu_req",
              "sender_name": "张同学",
              "message": "请问壳上有贴纸吗？",
              "contact_info": "QQ:123456",
              "status": "PENDING",
              "created_at": "2026-11-15T01:00:00Z",
              "messages": [
                {"id": "m1", "sender_role": "REQUESTER", "sender_name": "张同学", "content": "是在四楼捡到的吗", "created_at": "2026-11-15T01:00:00Z"},
                {"id": "m2", "sender_role": "OWNER", "sender_name": "李同学", "content": "是的，壳上有什么图案？", "created_at": "2026-11-15T01:02:00Z"},
                {"id": "m3", "sender_role": "REQUESTER", "sender_name": "张同学", "content": "请问壳上有贴纸吗？", "created_at": "2026-11-15T01:03:00Z"}
              ]
            }
            """.trimIndent()
        )
        val parsedDto = CampusCloudOidcHelper.parseMomentsContactRequestDto(reqJson, fallbackPostId = "mp_1")
        assertEquals(3, parsedDto.messages.size)
        assertEquals("OWNER", parsedDto.messages[1].senderRole)
        assertEquals("是的，壳上有什么图案？", parsedDto.messages[1].content)

        val postJson = org.json.JSONObject(
            """
            {
              "id": "mp_1",
              "type": "FOUND",
              "title": "捡到耳机盒",
              "category": "数码",
              "campus": "莲花街校区",
              "location": "图书馆",
              "description": "白色耳机盒",
              "contact": "需发起联系/认领申请后查看",
              "contact_visibility": "ON_REQUEST",
              "has_protected_contact": true,
              "is_owner": false,
              "pending_contact_requests_count": 2,
              "has_my_contact_request": true,
              "my_contact_request_status": "APPROVED"
            }
            """.trimIndent()
        )
        val parsedPost = CampusCloudOidcHelper.parseMomentsPostJson(postJson)!!
        assertEquals(2, parsedPost.pendingContactRequestsCount)
        assertTrue(parsedPost.hasMyContactRequest)
        assertEquals("APPROVED", parsedPost.myContactRequestStatus)

        val scrubbed = CampusCloudOidcHelper.sanitizeMomentsSnapshotForViewerReset(
            cn.edu.haut.campus.core.model.CampusMomentsSnapshot(posts = listOf(parsedPost))
        )
        assertEquals(0, scrubbed.posts.single().pendingContactRequestsCount)
        assertFalse(scrubbed.posts.single().hasMyContactRequest)
        assertEquals("", scrubbed.posts.single().myContactRequestStatus)

        // 3) #16 Legacy Computer Service Club venue ("大学生活动中心" or "8号教学楼") normalized to F01 W111
        val clubContentJson = org.json.JSONObject(
            """
            {
              "school_id": "haut",
              "version": 3,
              "clubs": [
                {
                  "id": "club_partner_computer_service",
                  "name": "大学生计算机服务社",
                  "category": "TECH_INNOVATION",
                  "activity_venue": "大学生活动中心 204",
                  "enabled": true
                }
              ]
            }
            """.trimIndent()
        )
        val parsedCatalog = CampusCloudOidcHelper.parseCampusContentJson(clubContentJson)!!
        val compClub = parsedCatalog.clubs.single()
        assertEquals("莲花街校区 学生宿舍F01 W111", compClub.activityVenue)
        assertEquals("学生宿舍F01", compClub.buildingName)
        assertEquals("W111", compClub.roomNumber)
    }

    // ---------- R3 §5：expected_price_micropeach 报价钉死 + 409 诚实再确认 ----------

    private fun submitPlanWithTransport(
        expectedPriceMicropeach: Long?,
        expectedCloudUserId: String? = null,
        nowEpochMillis: Long? = null,
        transport: (String, String, String?, String?, Map<String, String>) -> String
    ): CampusCloudOidcHelper.CloudPlanSubmissionOutcome =
        CampusCloudOidcHelper.submitCloudHostedReservationPlanDetailed(
            accessToken = "tok_price_test",
            studentNo = "2024000001",
            delegatedSecret = "delegated_secret_ok",
            targetDate = "2026-11-26",
            targetExecuteAtIso = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "05桌 A座",
            planIdempotencyKey = "plan_price_test_1",
            expectedPriceMicropeach = expectedPriceMicropeach,
            expectedCloudUserId = expectedCloudUserId,
            nowEpochMillis = nowEpochMillis ?: System.currentTimeMillis(),
            httpTransport = transport
        )

    @Test
    fun `plan create pins displayed price and maps 409 price drift to re-confirm outcome`() {
        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val driftOutcome = submitPlanWithTransport(expectedPriceMicropeach = 10_000L) { method, url, body, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"consent_1","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_1"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") -> {
                    planBodies.add(body.orEmpty())
                    """{"ok":false,"error":{"code":"PRICE_DRIFT","message":"云端服务价格已调整","detail":{"expected_price_micropeach":10000,"current_price_micropeach":15000}}}"""
                }
                else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"unexpected"}}"""
            }
        }

        // 1) 请求体必须钉入创建时展示的价格
        assertEquals(1, planBodies.size)
        val planBody = JSONObject(planBodies.single())
        assertTrue(planBody.has("expected_price_micropeach"))
        assertEquals(10_000L, planBody.getLong("expected_price_micropeach"))

        // 2) 409 价格漂移必须映射为诚实再确认结果（绝不静默改价重试）
        assertTrue(driftOutcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.PriceDriftConflict)
        val drift = driftOutcome as CampusCloudOidcHelper.CloudPlanSubmissionOutcome.PriceDriftConflict
        assertEquals(10_000L, drift.expectedPriceMicropeach)
        assertEquals(15_000L, drift.currentPriceMicropeach)

        // 3) 非价格类 CONFLICT 仍按普通明确拒绝处理（不得误判为价格漂移）
        val genericOutcome = submitPlanWithTransport(expectedPriceMicropeach = 10_000L) { method, url, _, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"consent_1","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_1"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") ->
                    """{"ok":false,"error":{"code":"CONFLICT","message":"duplicate active plan"}}"""
                else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"unexpected"}}"""
            }
        }
        assertTrue(genericOutcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.RejectedPrePersist)
        assertFalse(genericOutcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.PriceDriftConflict)

        // 4) 云端接受时照常 Accepted，且钉价字段存在于请求体
        val acceptOutcome = submitPlanWithTransport(expectedPriceMicropeach = 10_000L) { method, url, body, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"consent_1","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_1"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") -> {
                    assertTrue(JSONObject(body).getLong("expected_price_micropeach") == 10_000L)
                    """{"ok":true,"data":{"job_id":"job_srv_1","plan_id":"plan_srv_1"}}"""
                }
                else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"unexpected"}}"""
            }
        }
        assertEquals(
            "job_srv_1",
            (acceptOutcome as? CampusCloudOidcHelper.CloudPlanSubmissionOutcome.Accepted)?.remoteJobOrPlanId
        )
    }

    // ---------- R4-Q2/R5-D2：reservation-quote 报价单钉价（cloud 338d501+ 真实契约）+ quote 变更再确认 ----------

    /**
     * 真实 Cloud reservation-quote envelope 合成辅助（R6 起契约源头为
     * test/resources/reservation-quote-envelope.json，真实 handler 输出）：
     * {quote_id, cloud_user_id, amount_micropeach, price_version, unit, issued_at, expires_at, quote_hash}。
     * 默认值保留已发布旧契约形态（unit=MICROPEACH 兼容别名、price_version=1 旧整数），
     * 新契约形态由共享 fixture 用例覆盖。
     */
    private fun reservationQuoteEnvelope(
        quoteId: String? = "quote_srv_1",
        cloudUserId: String? = "cloud_user_A",
        amountMicropeach: Any? = 20_000,
        priceVersion: Any? = 1,
        unit: String? = "MICROPEACH",
        issuedAt: String? = "2026-11-15T17:00:00Z",
        expiresAt: Any? = "2027-01-01T00:00:00Z",
        quoteHash: String? = "quote_hash_fixture"
    ): String {
        val data = JSONObject()
        quoteId?.let { data.put("quote_id", it) }
        cloudUserId?.let { data.put("cloud_user_id", it) }
        amountMicropeach?.let { data.put("amount_micropeach", it) }
        priceVersion?.let { data.put("price_version", it) }
        unit?.let { data.put("unit", it) }
        issuedAt?.let { data.put("issued_at", it) }
        expiresAt?.let { data.put("expires_at", it) }
        quoteHash?.let { data.put("quote_hash", it) }
        return JSONObject().put("ok", true).put("data", data).toString()
    }

    /** 基础成功应答桩：统计全部写操作（quote 短路必须证明真·零写，而非仅"计划未 POST"） */
    private class CreatePlanStub {
        val mutatingCallCount = java.util.concurrent.atomic.AtomicInteger(0)
        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        var quoteResponse: () -> String = { """{"ok":false,"error":{"code":"NOT_FOUND","message":"no route"}}""" }
        var planPostResponse: () -> String = { """{"ok":true,"data":{"job_id":"job_stub","plan_id":"plan_stub"}}""" }

        fun transport(): (String, String, String?, String?, Map<String, String>) -> String =
            { method, url, body, _, _ ->
                when {
                    method == "GET" && url.endsWith("/api/v1/reservation-quote") -> quoteResponse()
                    method == "POST" -> {
                        mutatingCallCount.incrementAndGet()
                        when {
                            url.endsWith("/api/v1/me/consents") ->
                                """{"ok":true,"data":{"id":"consent_1","auth_version":1}}"""
                            url.endsWith("/api/v1/school-bindings") ->
                                """{"ok":true,"data":{"id":"bind_1"}}"""
                            url.endsWith("/complete") -> """{"ok":true,"data":{}}"""
                            url.endsWith("/api/v1/reservation-plans") -> {
                                planBodies.add(body.orEmpty())
                                planPostResponse()
                            }
                            else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"unexpected"}}"""
                        }
                    }
                    else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"unexpected"}}"""
                }
            }
    }

    @Test
    fun `plan create carries quote_id when server offers matching quote and re-drifts when quote price moves`() {
        // A) 真实 envelope：报价与确认价一致 → 计划体同时携带 quote_id + expected_price
        val stub = CreatePlanStub()
        stub.quoteResponse = { reservationQuoteEnvelope(quoteId = "quote_srv_1", amountMicropeach = 20_000) }
        val acceptedWithQuote = submitPlanWithTransport(expectedPriceMicropeach = 20_000L, transport = stub.transport())
        assertTrue(acceptedWithQuote is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.Accepted)
        val sentBody = JSONObject(stub.planBodies.single())
        assertEquals(20_000L, sentBody.getLong("expected_price_micropeach"))
        assertEquals("quote_srv_1", sentBody.getString("quote_id"))

        // B) quote 报价与本次钉入价不符 → 报价短路：真·零写（连同意/绑定 POST 都未发生）
        val stubB = CreatePlanStub()
        stubB.quoteResponse = { reservationQuoteEnvelope(quoteId = "quote_srv_2", amountMicropeach = 25_000) }
        val driftedOnQuote = submitPlanWithTransport(expectedPriceMicropeach = 20_000L, transport = stubB.transport())
        assertTrue(driftedOnQuote is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.PriceDriftConflict)
        val quoteDrift = driftedOnQuote as CampusCloudOidcHelper.CloudPlanSubmissionOutcome.PriceDriftConflict
        assertEquals(20_000L, quoteDrift.expectedPriceMicropeach)
        assertEquals(25_000L, quoteDrift.currentPriceMicropeach)
        assertEquals("quote_srv_2", quoteDrift.quote?.quoteId)
        assertEquals(
            "quote 报价漂移必须在任何写操作之前短路（真·零写 pre-persist）",
            0,
            stubB.mutatingCallCount.get()
        )
        assertEquals(0, stubB.planBodies.size)

        // C) legacy 云端无报价端点（明确 404）→ 请求体不携带 quote_id，仅凭 expected_price 照常创建
        val stubC = CreatePlanStub()
        stubC.quoteResponse = { """{"ok":false,"error":{"code":"NOT_FOUND","message":"no such route"}}""" }
        val acceptedLegacy = submitPlanWithTransport(expectedPriceMicropeach = 10_000L, transport = stubC.transport())
        assertTrue(acceptedLegacy is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.Accepted)
        val legacyBody = JSONObject(stubC.planBodies.single())
        assertFalse(legacyBody.has("quote_id"))
        assertEquals(10_000L, legacyBody.getLong("expected_price_micropeach"))
    }

    @Test
    fun `quote bad data and unknown errors fail closed with QuoteUnusable and zero writes`() {
        data class Case(val name: String, val response: () -> String)
        val cases = listOf(
            // 字符串金额（精度有损风险）→ 拒绝
            Case("string amount") { reservationQuoteEnvelope(amountMicropeach = "20000") },
            // 浮点金额 → 拒绝
            Case("float amount") { reservationQuoteEnvelope(amountMicropeach = 20000.5) },
            // 整型浮点 20000.0 → 仍为浮点类型，拒绝（手写原文避免序列化去尾零）
            Case("float-typed amount") {
                """{"ok":true,"data":{"quote_id":"q_f","cloud_user_id":"cloud_user_A","amount_micropeach":20000.0,"price_version":1,"unit":"MICROPEACH","issued_at":"2026-11-15T17:00:00Z","expires_at":"2027-01-01T00:00:00Z","quote_hash":"h"}}"""
            },
            // 负值 → 拒绝
            Case("negative amount") { reservationQuoteEnvelope(amountMicropeach = -500) },
            // 超界 → 拒绝
            Case("out of range amount") { reservationQuoteEnvelope(amountMicropeach = 200_000_000_000L) },
            // null 金额 → 拒绝
            Case("null amount") { reservationQuoteEnvelope(amountMicropeach = null) },
            // 未知计价单位 → 拒绝（允许集：PER_CONFIRMED_RESERVATION 契约值 + MICROPEACH 兼容别名）
            Case("unknown unit") { reservationQuoteEnvelope(unit = "PEACH") },
            // price_version 为不透明 STRING token：浮点/布尔/空串等畸形形态一律拒绝
            Case("float price_version") {
                val data = JSONObject(reservationQuoteEnvelope(priceVersion = null))
                    .getJSONObject("data")
                data.put("price_version", 1.5)
                JSONObject().put("ok", true).put("data", data).toString()
            },
            Case("blank price_version") { reservationQuoteEnvelope(priceVersion = "") },
            Case("boolean price_version") {
                val data = JSONObject(reservationQuoteEnvelope(priceVersion = null))
                    .getJSONObject("data")
                data.put("price_version", true)
                JSONObject().put("ok", true).put("data", data).toString()
            },
            Case("overlong price_version") {
                reservationQuoteEnvelope(priceVersion = "v".repeat(200))
            },
            // expires_at 已过期 → 拒绝
            Case("expired quote") { reservationQuoteEnvelope(expiresAt = "2020-01-01T00:00:00Z") },
            // expires_at 不可解析 → 拒绝
            Case("unparseable expires_at") { reservationQuoteEnvelope(expiresAt = "soon") },
            // 金额字段并存但不一致 → 拒绝，绝不暗选
            Case("inconsistent amount fields") {
                val data = JSONObject(reservationQuoteEnvelope(amountMicropeach = 20_000))
                    .getJSONObject("data")
                    .put("price_micropeach", 25_000)
                JSONObject().put("ok", true).put("data", data).toString()
            },
            // 非 JSON 且非 404 响应 → 未知错误，拒绝
            Case("non-json non-404 body") { "<html><body>502 Bad Gateway</body></html>" },
            // 未知服务端错误码（非 404 家族）→ 提示重取，绝不静默降级
            Case("unknown server error") { """{"ok":false,"error":{"code":"INTERNAL","message":"boom"}}""" },
            // data 缺失 → 拒绝
            Case("missing data") { """{"ok":true}""" }
        )
        for (c in cases) {
            val stub = CreatePlanStub()
            stub.quoteResponse = c.response
            val outcome = submitPlanWithTransport(expectedPriceMicropeach = 20_000L, transport = stub.transport())
            assertTrue(
                "case ${c.name} 必须是 QuoteUnusable，实际: $outcome",
                outcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.QuoteUnusable
            )
            assertEquals(
                "case ${c.name} 必须真·零写（绝不附未知金额 quote_id 也绝不静默降级）",
                0,
                stub.mutatingCallCount.get()
            )
        }

        // 传输层异常同样按"未知错误"提示重取，绝不静默降级为 legacy
        val throwingStub = CreatePlanStub()
        val throwOutcome = submitPlanWithTransport(expectedPriceMicropeach = 20_000L) { method, url, _, _, _ ->
            if (method == "GET" && url.endsWith("/api/v1/reservation-quote")) {
                throw java.io.IOException("connection reset")
            }
            throwingStub.transport()(method, url, null, null, emptyMap())
        }
        assertTrue(throwOutcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.QuoteUnusable)

        // 网关层 404 纯文本（无路由 legacy）→ 明确不支持，走 legacy expected-price 路径
        val text404Stub = CreatePlanStub()
        text404Stub.quoteResponse = { "404 Not Found" }
        val legacyOutcome = submitPlanWithTransport(expectedPriceMicropeach = 10_000L, transport = text404Stub.transport())
        assertTrue(legacyOutcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.Accepted)
        val legacyBody = JSONObject(text404Stub.planBodies.single())
        assertFalse(legacyBody.has("quote_id"))
        assertEquals(10_000L, legacyBody.getLong("expected_price_micropeach"))
    }

    @Test
    fun `quote bound to a different cloud user is rejected conservatively`() {
        // 报价归属他人账号 → 保守拒绝（绝不携带他人 quote_id 创建）
        val stub = CreatePlanStub()
        stub.quoteResponse = { reservationQuoteEnvelope(cloudUserId = "cloud_user_B", amountMicropeach = 20_000) }
        val outcome = CampusCloudOidcHelper.submitCloudHostedReservationPlanDetailed(
            accessToken = "tok_identity_test",
            studentNo = "2024000001",
            delegatedSecret = "delegated_secret_ok",
            targetDate = "2026-11-26",
            targetExecuteAtIso = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "05桌 A座",
            planIdempotencyKey = "plan_identity_test_1",
            expectedPriceMicropeach = 20_000L,
            expectedCloudUserId = "cloud_user_A",
            httpTransport = stub.transport()
        )
        assertTrue(outcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.QuoteUnusable)
        assertEquals(0, stub.mutatingCallCount.get())
    }

    // ---------- R6-1：共享契约 fixture（cloud apps/api 真实 handler 输出） ----------

    /**
     * 跨仓库共享契约 fixture（core/campusservices/src/test/resources/reservation-quote-envelope.json，
     * 由 cloud-in-school apps/api GET /api/v1/reservation-quote 真实 handler 生成）。
     * 消费 envelope 的 body 字段作为传输层原始响应——绝不自写一份等价 mock。
     */
    private fun reservationQuoteFixtureBody(): JSONObject {
        val raw = requireNotNull(javaClass.getResourceAsStream("/reservation-quote-envelope.json")) {
            "缺少共享契约 fixture reservation-quote-envelope.json"
        }.bufferedReader().use { it.readText() }
        val envelope = JSONObject(raw)
        assertEquals(200, envelope.getInt("http_status"))
        val body = envelope.getJSONObject("body")
        assertTrue(body.getBoolean("ok"))
        return body
    }

    /** 以 fixture 为底对 data 字段做单点变更，返回响应体字符串（拒绝路径用例） */
    private fun fixtureBodyVariant(body: JSONObject, mutate: (JSONObject) -> Unit): String {
        val copy = JSONObject(body.toString())
        mutate(copy.getJSONObject("data"))
        return copy.toString()
    }

    /** fixture 签发后 1 分钟：报价仍处有效期内的判定时刻 */
    private fun fixtureIssuedNow(body: JSONObject): Long =
        java.time.Instant.parse(body.getJSONObject("data").getString("issued_at"))
            .toEpochMilli() + 60_000L

    @Test
    fun `real cloud reservation-quote fixture parses to usable quote and pins quote_id plus expected price`() {
        val body = reservationQuoteFixtureBody()
        val data = body.getJSONObject("data")
        val nowMs = fixtureIssuedNow(body)

        // 1) 真实 envelope（unit=PER_CONFIRMED_RESERVATION + 不透明字符串 price_version）
        //    解析为合法报价；与钉入价一致 → 创建请求同时携带 quote_id + expected_price_micropeach
        val stub = CreatePlanStub()
        stub.quoteResponse = { body.toString() }
        val outcome = submitPlanWithTransport(
            expectedPriceMicropeach = data.getLong("amount_micropeach"),
            expectedCloudUserId = data.getString("cloud_user_id"),
            nowEpochMillis = nowMs,
            transport = stub.transport()
        )
        assertTrue(outcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.Accepted)
        val sent = JSONObject(stub.planBodies.single())
        assertEquals(data.getString("quote_id"), sent.getString("quote_id"))
        assertEquals(data.getLong("amount_micropeach"), sent.getLong("expected_price_micropeach"))

        // 2) fixture 金额变体（再涨价）→ 预报价短路为诚实再确认；带回的合法 quote 对象
        //    如实透出真实契约字段（字符串 price_version token / PER_CONFIRMED_RESERVATION unit）
        val stubDrift = CreatePlanStub()
        stubDrift.quoteResponse = {
            fixtureBodyVariant(body) { it.put("amount_micropeach", 15_000) }
        }
        val driftOutcome = submitPlanWithTransport(
            expectedPriceMicropeach = data.getLong("amount_micropeach"),
            expectedCloudUserId = data.getString("cloud_user_id"),
            nowEpochMillis = nowMs,
            transport = stubDrift.transport()
        )
        assertTrue(driftOutcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.PriceDriftConflict)
        val drift = driftOutcome as CampusCloudOidcHelper.CloudPlanSubmissionOutcome.PriceDriftConflict
        assertEquals(10_000L, drift.expectedPriceMicropeach)
        assertEquals(15_000L, drift.currentPriceMicropeach)
        val quote = drift.quote!!
        assertEquals(data.getString("quote_id"), quote.quoteId)
        assertEquals("price-library-cloud-2026-11-v1", quote.priceVersion)
        assertEquals("PER_CONFIRMED_RESERVATION", quote.unit)
        assertEquals(data.getString("cloud_user_id"), quote.cloudUserId)
        assertEquals(
            java.time.Instant.parse(data.getString("expires_at")).toEpochMilli(),
            quote.expiresAtEpochMillis
        )
        assertEquals("报价漂移必须在任何写操作之前短路（真·零写）", 0, stubDrift.mutatingCallCount.get())
    }

    @Test
    fun `fixture variants fail closed for expired malformed or legacy-shaped quotes`() {
        val body = reservationQuoteFixtureBody()
        val data = body.getJSONObject("data")
        val nowMs = fixtureIssuedNow(body)
        val fixtureAmount = data.getLong("amount_micropeach")
        val cloudUserId = data.getString("cloud_user_id")
        val expiredNowMs = java.time.Instant.parse(data.getString("expires_at"))
            .toEpochMilli() + 1_000L

        data class Case(val name: String, val now: Long = nowMs, val response: () -> String)
        val unusableCases = listOf(
            // 原始 fixture 的 expires_at 已早于判定时刻 → 过期拒绝
            Case("expired fixture quote", now = expiredNowMs) { body.toString() },
            // expires_at 不可解析 → 拒绝
            Case("unparseable expires_at") {
                fixtureBodyVariant(body) { it.put("expires_at", "soon") }
            },
            // amount 缺失 → 拒绝
            Case("missing amount") {
                fixtureBodyVariant(body) { it.remove("amount_micropeach") }
            },
            // amount 字符串（有损风险）→ 拒绝
            Case("string amount") {
                fixtureBodyVariant(body) { it.put("amount_micropeach", "10000") }
            },
            // 未知计价单位 → 拒绝
            Case("unknown unit") {
                fixtureBodyVariant(body) { it.put("unit", "PER_HOUR") }
            },
            // 畸形 price_version（浮点/布尔/空串）→ 拒绝
            Case("float price_version") {
                fixtureBodyVariant(body) { it.put("price_version", 1.5) }
            },
            Case("blank price_version") {
                fixtureBodyVariant(body) { it.put("price_version", "  ") }
            },
            // 报价归属他人账号 → 拒绝
            Case("foreign cloud_user_id") {
                fixtureBodyVariant(body) { it.put("cloud_user_id", "someone_else") }
            }
        )
        for (c in unusableCases) {
            val stub = CreatePlanStub()
            stub.quoteResponse = c.response
            val outcome = submitPlanWithTransport(
                expectedPriceMicropeach = fixtureAmount,
                expectedCloudUserId = cloudUserId,
                nowEpochMillis = c.now,
                transport = stub.transport()
            )
            assertTrue(
                "case ${c.name} 必须是 QuoteUnusable，实际: $outcome",
                outcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.QuoteUnusable
            )
            assertEquals("case ${c.name} 必须真·零写", 0, stub.mutatingCallCount.get())
        }

        // 已发布旧契约形态仍兼容：unit=MICROPEACH 别名 + price_version 旧整数 → 合法报价
        val stubLegacy = CreatePlanStub()
        stubLegacy.quoteResponse = {
            fixtureBodyVariant(body) {
                it.put("unit", "MICROPEACH")
                it.put("price_version", 1)
            }
        }
        val legacyOutcome = submitPlanWithTransport(
            expectedPriceMicropeach = fixtureAmount,
            expectedCloudUserId = cloudUserId,
            nowEpochMillis = nowMs,
            transport = stubLegacy.transport()
        )
        assertTrue(legacyOutcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.Accepted)
        assertEquals(
            data.getString("quote_id"),
            JSONObject(stubLegacy.planBodies.single()).getString("quote_id")
        )
    }

    @Test
    fun `expired or lost quote at plan post maps to honest price reconfirmation`() {
        val body = reservationQuoteFixtureBody()
        val data = body.getJSONObject("data")
        val nowMs = fixtureIssuedNow(body)

        // 预报价合法 → 但 POST 时服务端报价已过期/服务重启丢 quote/钉价不符：
        // 409 报价失效家族一律映射为诚实再确认（绝不按旧 quote 静默重试）
        for (code in listOf("QUOTE_EXPIRED", "QUOTE_NOT_FOUND", "QUOTE_STALE", "QUOTE_MISMATCH")) {
            val stub = CreatePlanStub()
            stub.quoteResponse = { body.toString() }
            stub.planPostResponse = {
                """{"ok":false,"error":{"code":"$code","message":"quote no longer valid","detail":{"expected_price_micropeach":10000,"current_price_micropeach":12000}}}"""
            }
            val outcome = submitPlanWithTransport(
                expectedPriceMicropeach = data.getLong("amount_micropeach"),
                expectedCloudUserId = data.getString("cloud_user_id"),
                nowEpochMillis = nowMs,
                transport = stub.transport()
            )
            assertTrue(
                "code=$code 必须映射为诚实再确认，实际: $outcome",
                outcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.PriceDriftConflict
            )
            val drift = outcome as CampusCloudOidcHelper.CloudPlanSubmissionOutcome.PriceDriftConflict
            assertEquals(10_000L, drift.expectedPriceMicropeach)
            assertEquals(12_000L, drift.currentPriceMicropeach)
        }
    }
    @Test
    fun `Cloud 实际 handler 错误 fixture 保留未知状态且报价失败零写`() {
        val raw = requireNotNull(javaClass.getResourceAsStream("/reservation-error-envelopes.json"))
            .bufferedReader().use { it.readText() }
        val cases = JSONObject(raw).getJSONArray("cases")
        val quoteBody = reservationQuoteFixtureBody()
        val quoteData = quoteBody.getJSONObject("data")
        for (index in 0 until cases.length()) {
            val item = cases.getJSONObject(index)
            val body = item.getJSONObject("body").toString()
            val stub = CreatePlanStub()
            val creating = item.getString("name") in setOf("create_unknown", "create_uncommitted")
            stub.quoteResponse = { if (creating) quoteBody.toString() else body }
            if (creating) stub.planPostResponse = { body }
            val outcome = submitPlanWithTransport(
                expectedPriceMicropeach = quoteData.getLong("amount_micropeach"),
                expectedCloudUserId = quoteData.getString("cloud_user_id"),
                nowEpochMillis = fixtureIssuedNow(quoteBody),
                transport = stub.transport()
            )
            if (creating) {
                if (item.getString("name") == "create_uncommitted") {
                    assertTrue(outcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.RejectedPrePersist)
                } else {
                    assertTrue(outcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.ResponseAmbiguous)
                }
                assertEquals(1, stub.planBodies.size)
            } else {
                assertTrue(outcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.QuoteUnusable)
                assertEquals(0, stub.mutatingCallCount.get())
            }
        }
    }

}
