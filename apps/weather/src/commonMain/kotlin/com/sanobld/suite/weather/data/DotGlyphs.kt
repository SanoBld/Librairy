package com.sanobld.suite.weather.data

/**
 * The weather drawn with a few big points, as on the screens of Nothing Weather. The drawings are our own.
 * '#' is a lit point. Each frame has the same size, so a picture can change without moving.
 */
object DotGlyphs {
    private fun rows(vararg r: String): List<String> {
        val w = r.maxOf { it.length }
        return r.map { it.padEnd(w, '.') }
    }

    private val sun = rows(
        ".....#.....",
        "..#.....#..",
        "....###....",
        "...#####...",
        "#..#####..#",
        "...#####...",
        "....###....",
        "..#.....#..",
        ".....#.....",
    )
    private val moon = rows(
        "...###.....",
        "..###......",
        ".###.......",
        ".###.......",
        ".####......",
        ".#####...##",
        "..########.",
        "...######..",
        "....####...",
    )
    private val cloud = rows(
        "......###....",
        ".....#####...",
        "..##.######..",
        ".###########.",
        "#############",
        "#############",
        ".###########.",
    )
    private val sunCloud = rows(
        "........#....",
        ".....#.....#.",
        ".......###...",
        "....##.####..",
        "...#####.....",
        "..#######.##.",
        ".##########..",
        "###########..",
        ".#########...",
    )
    private val moonCloud = rows(
        ".......###...",
        "......###....",
        "......###....",
        "....##.####..",
        "...#####.....",
        "..#######....",
        ".##########..",
        "###########..",
        ".#########...",
    )
    private val top = rows(
        "......###....",
        ".....#####...",
        "..##.######..",
        ".###########.",
        "#############",
        ".###########.",
    )

    private fun under(vararg r: String): List<String> = top + rows(*r).map { it.padEnd(13, '.') }

    /** [frame] counts up: rain falls, rays and stars blink. Frame 0 is the still picture. */
    fun of(sky: Sky, day: Boolean, frame: Int = 0): List<String> {
        val step = frame.mod(3)
        fun drop(pattern: (Int) -> String) = List(3) { pattern((it - step).mod(3)) }.toTypedArray()
        return when {
            sky.thunder -> under(
                ".............",
                "......##.....",
                if (step == 1) "....." else ".....##......",
                if (step == 1) "....." else "....#####....",
                if (step == 1) "....." else "......##.....",
                if (step == 1) "....." else ".....#.......",
            )
            sky.fog -> rows(
                "..#########..",
                ".............",
                if (step == 1) ".###########." else "###########..",
                ".............",
                if (step == 1) "###########.." else ".###########.",
                ".............",
                "..#########..",
            )
            sky.fall == Fall.Snow -> under(".............", *drop { listOf("..#...#...#..", "....#...#....", ".#...#...#...")[it] })
            sky.fall == Fall.Sleet -> under(".............", *drop { listOf("..#...#...#..", ".#..........#", "......#......")[it] })
            sky.fall != Fall.None && sky.amount > 0.5f -> under(".............", *drop { listOf("..#..#..#..#.", ".#..#..#..#..", "...........#.")[it] }, ".#..#..#.....")
            sky.fall != Fall.None -> under(".............", *drop { listOf("...#...#...#.", "..#...#...#..", ".............")[it] })
            sky.open && sky.clouds >= 0.25f -> if (day) sunCloud else moonCloud
            sky.open && day -> if (step == 1) blink(sun) else sun
            sky.open -> if (step == 1) stars(moon, false) else stars(moon, true)
            else -> cloud
        }
    }

    /** Every other ray goes out for a moment. */
    private fun blink(s: List<String>) = s.mapIndexed { y, r -> if (y == 1 || y == 7) r.replace('#', '.') else r }

    private fun stars(s: List<String>, first: Boolean) = s.mapIndexed { y, r ->
        when {
            y == 1 && first -> r.substring(0, 8) + "#" + r.substring(9)
            y == 3 && !first -> r.substring(0, 9) + "#" + r.substring(10)
            else -> r
        }
    }
}
