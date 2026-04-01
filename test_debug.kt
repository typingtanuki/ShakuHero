fun main() {
    val notation = "[My Song] ロリ|ロ|リ|ロ|"
    val result = com.shaku.hero.data.SongNotationParser.parseNotation(notation)
    println("Result: $result")
    println("Song name: ${result.first}")
    println("Notes count: ${result.second.size}")
}