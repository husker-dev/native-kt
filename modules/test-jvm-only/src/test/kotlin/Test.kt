import kotlinx.coroutines.test.runTest
import natives.jvm.MyDictionary
import natives.jvm.loadLibJvmOnlyTest
import kotlin.test.Test

class Test {

    @Test
    fun helloWorld() = runTest {
        loadLibJvmOnlyTest()

        MyDictionary(123, "")
        natives.jvm.helloWorld()
    }
}