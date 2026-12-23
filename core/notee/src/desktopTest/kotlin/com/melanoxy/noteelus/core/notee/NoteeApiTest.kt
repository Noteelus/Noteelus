package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class NoteeApiTest {

    private val github = NoteeKey("api.github.com", "ghp_secret")
    private val keys = NoteeKeyVault { name -> github.takeIf { name == "github" } }

    // The values of a note: chemin, champ, v and n, and anything else names nothing
    private val values = mapOf(
        "chemin" to NoteeData.Text("/user"),
        "champ" to NoteeData.Text("{{github}}"),
        "v" to NoteeData.Text("Paris\nX-Autre: 1"),
        "n" to NoteeData.Number(45.78),
        "ville" to NoteeData.Text("Clermont-Ferrand ?&="),
    )

    private fun requestOf(body: String, title: String = "gh") = readNoteeApiRequest(
        title, body, { source -> values[source.trim()] ?: NoteeData.Error(NoteeFormulaProblem.UnknownName, listOf(source)) }, keys
    )

    private fun shown(request: NoteeApiRequestOrCard) = when (request) {
        is NoteeApiRequest -> "${request.name} ${request.host} ${request.url}" + request.headers.joinToString("") { " | ${it.first}: ${it.second}" }
        is NoteeApiCard -> "card ${request.problem}${request.args}"
    }

    // 159 to 162: the host is typed, and ends at / ? # :port or the line end. GET is written so
    @Test
    fun theHostIsTypedAndEndsWhereItShould() {
        assertEquals(
            listOf(
                "card GetExpected[]", "card GetExpected[]", "gh api.example.com https://api.example.com:8443/v1", "card HttpsOnly[]",
                "gh api.github.com https://api.github.com", "gh api.github.com https://API.github.com#x", "card GetExpected[]",
                "card GetExpected[]", "card GetExpected[]", "card GetExpected[]", "card GetExpected[]", "card GetExpected[]",
            ),
            listOf(
                "GET https://api.github.com\${chemin}", "GET https://api.github.com@evil.example/user", "GET https://api.example.com:8443/v1",
                "GET http://example.com/", "GET https://api.github.com", "GET https://API.github.com#x", "GET https://",
                "GET https://a.com:123456/", "POST https://a.com/", "GET https://a.com/a b", "GETx https://a.com/", "get http://a.com/",
            ).map { shown(requestOf(it)) }
        )
    }

    // 163, 164, 169: a $name is sent as typed; a value filled in is URL-encoded, and never read again
    @Test
    fun whatIsFilledInIsSentOnceAndNeverReadAgain() {
        assertEquals(
            listOf(
                "gh api.example.com https://api.example.com/v1/items?\$top=10&\$filter=x",
                "gh api.github.com https://api.github.com/search?q=%7B%7Bgithub%7D%7D",
                "gh api.example.com https://api.example.com/?ville=\$ville&v=Clermont-Ferrand%20%3F%26%3D&lat=45.78",
                "gh api.github.com https://api.github.com/user?k=ghp_secret",
                "card NoValue[\${nope}]",
                "gh api.github.com https://api.github.com/?a=\${unclosed",
            ),
            listOf(
                "GET https://api.example.com/v1/items?\$top=10&\$filter=x",
                "GET https://api.github.com/search?q=\${champ}",
                "GET https://api.example.com/?ville=\$ville&v=\${ville}&lat=\${n}",
                "GET https://api.github.com/user?k={{github}}",
                "GET https://api.github.com/?\${nope}",
                "GET https://api.github.com/?a=\${unclosed",
            ).map { shown(requestOf(it)) }
        )
    }

    // 165: a header filled in can never make another header
    @Test
    fun aHeaderValueThatHoldsALineBreakIsACard() {
        assertEquals("card ControlInHeader[X-Ville]", shown(requestOf("GET https://api.example.com/\nX-Ville: \${v}")))
        assertEquals(
            "gh api.github.com https://api.github.com/user | Authorization: Bearer ghp_secret | Accept: application/json",
            shown(requestOf("GET https://api.github.com/user\nAuthorization: Bearer {{github}}\n\nAccept: application/json"))
        )
        assertEquals("card HeaderExpected[pas un en-tête]", shown(requestOf("GET https://api.github.com/user\npas un en-tête")))
    }

    // 166, 167: a key goes to its own host only, and one this device does not hold says so
    @Test
    fun aKeyGoesToItsOwnHostOnly() {
        assertEquals("card KeyForAnotherHost[github, api.github.com]", shown(requestOf("GET https://api.example.com/?k={{github}}")))
        assertEquals("card KeyForAnotherHost[github, api.github.com]", shown(requestOf("GET https://api.example.com/\nAuthorization: {{github}}")))
        assertEquals("card KeyMissing[gitlab, gitlab.com]", shown(requestOf("GET https://gitlab.com/\nPRIVATE-TOKEN: {{gitlab}}")))
    }

    // 168: the fence line names one name, its settings after it
    @Test
    fun anApiHasOneNameOnItsFenceLine() {
        assertEquals(listOf("meteo", "meteo", null, null, "_x2", null), listOf("meteo", "meteo {every=1h}", "Météo Clermont", "", "_x2", "2x").map { noteeApiNameOf(it) })
        assertEquals("card NameExpected[]", shown(requestOf("GET https://a.com/", title = "Météo Clermont")))
    }

    // 169: a $name that names a value of the note is sent as typed, and the editor says to write ${name}
    @Test
    fun aDollarNameOfTheNoteInAnApiIsHinted() {
        val text = "::var{ville=Clermont}\n```api m\nGET https://a.com/?ville=\$ville&\$top=10\n```"
        val line = text.indexOf("GET")

        assertEquals(
            listOf(NoteeEditorHint(line, line + "GET https://a.com/?ville=\$ville&\$top=10".length, NoteeEditorHintKind.DollarInAnApi, listOf("ville"))),
            noteeEditorHints(text)
        )
    }

    // What a request shows or logs never holds a key
    @Test
    fun aRequestAndAKeyNeverShowTheSecret() {
        val request = requestOf("GET https://api.github.com/user?k={{github}}\nAuthorization: Bearer {{github}}")
        assertFalse("ghp_secret" in request.toString())
        assertFalse("ghp_secret" in github.toString())
    }
}
