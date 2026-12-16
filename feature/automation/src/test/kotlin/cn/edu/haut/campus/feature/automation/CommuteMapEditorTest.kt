package cn.edu.haut.campus.feature.automation

import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.automation.BuiltinAutomationTypes
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.feature.automation.preview.AutomationPreviewFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CommuteMapEditorTest {
    @Test
    fun oldRuleRequiresRealTravelInputAndDoesNotKeepTheOriginAsDestination() {
        val scope = AutomationPreviewFixtures.scope
        val template = requireNotNull(BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_CROSS_CAMPUS_COMMUTE))
        val base = template.instantiate(scope)
        val specBeforeUpgrade = base.conditions.single { it.type == BuiltinAutomationTypes.CONDITION_COMMUTE_TIME }
        val old = base.copy(conditions = listOf(specBeforeUpgrade.copy(config = JsonValue.Obj(
            specBeforeUpgrade.config.fields - "fromCampus" + ("toCampus" to JsonValue.Str("haut-lianhuajie"))
        ))))
        val draft = draftFromRule(old)
        assertEquals("", draft.travelMinutesText)
        assertEquals("haut-lianhuajie", draft.campusIdText)
        assertFalse(draft.enabled)
        assertNotNull(draft.copy(dataFreshness = false).validate())
        assertNotNull(draft.copy(travelMinutesText = "0").validate())
        val saved = draft.copy(
            commuteFromCampusText = "haut-songshanlu", travelMinutesText = "38"
        ).toRule(scope)
        val spec = saved.conditions.single { it.type == BuiltinAutomationTypes.CONDITION_COMMUTE_TIME }
        assertEquals("haut-songshanlu", spec.config.str("fromCampus"))
        assertNull(spec.config.str("toCampus"))
        assertEquals(38, spec.config.obj("travelMinutes")?.intOrNull())
        assertEquals(120, spec.config.obj("maxMinutes")?.intOrNull())
        assertEquals("38", draftFromRule(saved).travelMinutesText)
        assertEquals(BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION, saved.actions.single().type)
    }
}
