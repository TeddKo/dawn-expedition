package dawn.desktop.statusbar

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SkillBookTest {
    @Test
    fun `원정대장의 기술은 직업 자료의 단계와 갈래를 따른다`() {
        val first = skillsOf("swordsman-m1")
        assertEquals(SkillFx(FxShape.Slash, FxTone.Steel, detail = FxDetail.Sparks), first.basic)
        assertEquals(SkillFx(FxShape.Shield, FxTone.Steel, size = 2, detail = FxDetail.Sparks), first.skill)
        assertEquals(FxShape.Shield, skillsOf("swordsman-f2a").skill.shape)
        assertEquals(FxTone.Light, skillsOf("swordsman-f2a").skill.tone)
        assertEquals(FxTone.Crystal, skillsOf("swordsman-f3b").skill.tone)
    }

    @Test
    fun `환수와 마물의 기술은 자료에서 읽는다`() {
        assertEquals(SkillFx(FxShape.Shield, FxTone.Forest, 2, detail = FxDetail.Leaves), skillsOf("moru-1").skill)
        assertEquals(FxShape.Aura, skillsOf("moru-3").skill.shape)
        assertEquals(SkillFx(FxShape.Slash, FxTone.Forest, detail = FxDetail.Leaves), skillsOf("moru-1").basic)
        assertEquals(FxShape.Shot, skillsOf("deoksae").skill.shape)
    }

    @Test
    fun `모든 직업, 환수, 마물에 기술이 있다`() {
        val keys = jobKeys.map { "$it-m1" } + petKeys.map { "$it-2" } + beastKeys
        keys.forEach { assertNotEquals(wildSkills, skillsOf(it), it) }
        assertEquals(listOf(12, 40, 48), listOf(jobKeys.size, petKeys.size, beastKeys.size))
    }

    @Test
    fun `보스의 기술은 지역마다 자료의 큰 기술이 필살기다`() {
        (0 until 6).forEach { assertEquals(4, bossSkillsOf(bossArtOf(it, mid = false)).skill.size, "$it") }
        assertEquals(FxShape.Vortex, bossSkillsOf(bossArtOf(0, mid = false)).skill.shape)
        assertEquals(FxShape.Beam, bossSkillsOf(bossArtOf(1, mid = false)).skill.shape)
    }
}
