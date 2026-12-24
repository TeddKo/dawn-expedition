package dawn.core.statusbar

import dawn.core.usage.LimitWindow

private val regions = listOf("forest", "canyon", "volcano", "drowned", "frost", "night")

private const val REGION_STAGES = 20
private const val MID_STAGE = 10
private const val HOUR_MILLIS = 3_600_000L

/** 활동, 스테이지, 리타이어한 한도 창에 맞는 배경의 파일 이름. */
fun sceneOf(
    activity: Activity,
    stage: Int,
    resting: LimitWindow = LimitWindow.Session,
): String {
    val index = (stage.coerceAtLeast(1) - 1) % (regions.size * REGION_STAGES)
    val region = regions[index / REGION_STAGES]
    val step = index % REGION_STAGES + 1
    return when (activity) {
        Activity.BossFight -> {
            "$region-boss"
        }

        Activity.Growth -> {
            "growth"
        }

        Activity.Upkeep -> {
            "camp"
        }

        Activity.Resting -> {
            "village-night"
        }

        Activity.Retired -> {
            if (resting == LimitWindow.Weekly) "rest-spring" else "rest-ward"
        }

        Activity.Onslaught, Activity.Hunting, Activity.Patrol -> {
            when {
                step < MID_STAGE -> "$region-road"
                step == MID_STAGE -> "$region-mid"
                step < REGION_STAGES -> "$region-deep"
                else -> "$region-boss"
            }
        }
    }
}

/** 전투가 생기기 전의 임시 스테이지. 한 시간마다 여섯 지역의 길과 깊은 곳 12곳을 차례로 순회. */
fun touringStage(now: Long): Int = now.floorDiv(HOUR_MILLIS).mod(regions.size * 2) * MID_STAGE + 1
