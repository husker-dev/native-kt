import natives.freetype.helloWorld
import natives.freetype.loadLibFreetypeBindings


fun main() = loadLibFreetypeBindings {
    helloWorld()
}