package app.eddy.browser.biotech

import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** Small, offline LaTeX-to-MathML translator. Supports ordinary scientific notation only. */
internal object GeneiskiMath {
    private val commands = mapOf("alpha" to "α","beta" to "β","gamma" to "γ","delta" to "δ","Delta" to "Δ","epsilon" to "ε","theta" to "θ","lambda" to "λ","mu" to "μ","nu" to "ν","pi" to "π","rho" to "ρ","sigma" to "σ","tau" to "τ","phi" to "φ","chi" to "χ","psi" to "ψ","omega" to "ω","infty" to "∞","times" to "×","cdot" to "·","pm" to "±","leq" to "≤","geq" to "≥","neq" to "≠","approx" to "≈","rightarrow" to "→","sum" to "∑","int" to "∫","partial" to "∂","nabla" to "∇","log" to "log","ln" to "ln","exp" to "exp")
    fun escape(s: String)=s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;")
    fun mathml(latex: String): String? = runCatching {
        require(latex.length in 1..600)
        class Parser(val input:String) {
            var i=0
            fun space(){while(i<input.length && input[i].isWhitespace())i++}
            fun sequence(depth:Int,close:Boolean=false):String {
                require(depth<16); val b=StringBuilder()
                while(i<input.length){
                    space();if(i>=input.length)break
                    if(input[i]=='}'){require(close);i++;return "<mrow>$b</mrow>"}
                    var item=atom(depth+1)
                    while(i<input.length && input[i] in "_^"){
                        val c=input[i++]; val v=atom(depth+1)
                        item=if(c=='_')"<msub>$item$v</msub>" else "<msup>$item$v</msup>"
                    }
                    b.append(item)
                }
                require(!close)
                return "<mrow>$b</mrow>"
            }
            fun atom(depth:Int):String {
                require(depth<16);space();require(i<input.length)
                val c=input[i++]
                if(c=='{')return sequence(depth+1,true)
                if(c=='\\'){
                    val start=i; while(i<input.length&&input[i].isLetter())i++
                    val cmd=input.substring(start,i)
                    return when(cmd){
                        "frac" -> {val a=atom(depth+1);val b=atom(depth+1);"<mfrac>$a$b</mfrac>"}
                        "sqrt" -> "<msqrt>${atom(depth+1)}</msqrt>"
                        "left","right" -> atom(depth+1)
                        "mathrm","text" -> atom(depth+1)
                        else -> commands[cmd]?.let{"<mi>${escape(it)}</mi>"}?:error("Unsupported command")
                    }
                }
                if(c.isDigit()||c=='.'){
                    val a=i-1;while(i<input.length&&(input[i].isDigit()||input[i]=='.'))i++
                    return "<mn>${escape(input.substring(a,i))}</mn>"
                }
                val tag=if(c.isLetter())"mi" else "mo"
                require(c!='}')
                return "<$tag>${escape(c.toString())}</$tag>"
            }
        }
        val p=Parser(latex);p.sequence(0)
    }.getOrNull()
}
@Composable
internal fun GeneiskiMathFormula(latex:String){
    val markup=remember(latex){GeneiskiMath.mathml(latex)}
    if(markup==null){Text(latex,style=MaterialTheme.typography.bodyMedium);return}
    AndroidView(
        factory={ctx->WebView(ctx).apply{
            settings.javaScriptEnabled=false
            settings.allowFileAccess=false
            settings.allowContentAccess=false
            settings.blockNetworkLoads=true
            setBackgroundColor(android.graphics.Color.WHITE)
            isVerticalScrollBarEnabled=false
        }},
        modifier=Modifier.fillMaxWidth().height(if(latex.contains("\\frac")) 100.dp else 70.dp),
        update={view->view.loadDataWithBaseURL(null,"<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{margin:8px;background:white;color:#253532;font-size:20px}math{font-size:1.15em}</style></head><body><math xmlns='http://www.w3.org/1998/Math/MathML' display='block'>$markup</math></body></html>","text/html","UTF-8",null)},
        onRelease={it.destroy()}
    )
}
