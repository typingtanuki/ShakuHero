import com.shaku.hero.data.SongNotationParser

fun main() {
    val notation = "[My Song] ロリ|ロ|リ|ロ|"
    val result = SongNotationParser.parseNotation(notation)
    println("Song name: '${result.first}'")
    println("Notes count: ${result.second.size}")
    
    // Test the basic case
    val notation2 = "乙ロ甲ツメ"
    val result2 = SongNotationParser.parseNotation(notation2)
    println("Basic song name: ${result2.first}")
    println("Basic notes count: ${result2.second.size}")
}