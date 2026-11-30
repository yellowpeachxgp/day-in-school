package cn.edu.haut.campus.core.database

import java.util.Base64
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentPackBearerSubjectTest {
    private val active = CampusRepository.CloudIdentitySessionSnapshot("profile-a", "viewer-a", 5, "synthetic-origin", "subject-a")

    @Test
    fun comparesBothCloudAndSsoSubjectsBeforeARead() {
        assertTrue(contentPackBearerMatches(fixture("viewer-a", "subject-a"), active))
        assertFalse(contentPackBearerMatches(fixture("viewer-b", "subject-a"), active))
        assertFalse(contentPackBearerMatches(fixture("viewer-a", "subject-b"), active))
        assertFalse(contentPackBearerMatches("synthetic-invalid", active))
    }

    private fun fixture(viewer: String, subject: String): String {
        val claims = """{"sub":"$viewer","sso_sub":"$subject"}"""
        val segment = Base64.getUrlEncoder().withoutPadding().encodeToString(claims.toByteArray(Charsets.UTF_8))
        return "fixture." + segment + ".fixture"
    }
}
