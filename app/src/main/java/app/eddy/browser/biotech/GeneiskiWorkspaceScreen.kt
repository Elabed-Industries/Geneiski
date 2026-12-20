package app.eddy.browser.biotech

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun GeneiskiConnectionsPanel() {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val connections=remember { GeneiskiConnections(context) }
    var endpoint by remember { mutableStateOf(connections.endpoint) }
    var model by remember { mutableStateOf(connections.model) }
    var token by remember { mutableStateOf("") }
    var allow by remember { mutableStateOf(connections.enabled) }
    var google by remember { mutableStateOf(connections.googleEmail.orEmpty()) }
    var galaxy by remember { mutableStateOf(connections.galaxyUrl) }
    var galaxyKey by remember { mutableStateOf("") }
    var galaxyStatus by remember { mutableStateOf("Not verified in this session") }
    var notice by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var workflowId by remember { mutableStateOf("") }
    var historyId by remember { mutableStateOf("") }
    var inputs by remember { mutableStateOf("{}") }
    var invokeId by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var galaxyReply by remember { mutableStateOf("") }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        try {
            val account=GoogleSignIn.getSignedInAccountFromIntent(result.data).getResult(com.google.android.gms.common.api.ApiException::class.java)
            val idToken=account.idToken ?: error("Google ID token missing")
            FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(idToken,null)).addOnCompleteListener { task ->
                if(task.isSuccessful) { google=connections.googleEmail.orEmpty(); notice="Google account authenticated." }
                else notice="Google authentication failed. Check Firebase configuration."
                busy=false
            }
        } catch(e: Exception) { notice="Sign-in cancelled or not configured"; busy=false }
    }
    fun async(action: suspend ()->Unit) { if(busy) return; busy=true; scope.launch {
        try { action() } catch(e: CancellationException) { throw e }
        catch(e: Exception) { notice=e.message?.take(250) ?: "Request failed" } finally { busy=false }
    }}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Connections",style=MaterialTheme.typography.headlineSmall)
        Text("Local computation works without accounts. Register and authenticate before using external services.")
        Text("Language model",style=MaterialTheme.typography.titleMedium)
        Text("OpenAI-compatible chat-completions endpoint. Only bounded reports are sent when enabled.")
        OutlinedTextField(endpoint,{endpoint=it},label={Text("Full HTTPS chat-completions URL")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(model,{model=it},label={Text("Model ID")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(token,{token=it},label={Text("API key (leave blank to retain saved key)")},visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) { Switch(allow,{allow=it}); Text("Allow report synthesis over network") }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={try { connections.saveLlm(endpoint,model,token,allow); token=""; notice="Provider saved; tested only when used." } catch(e:Exception){notice=e.message.orEmpty()} }){Text("Save provider")}
            TextButton(onClick={connections.clearLlm();allow=false;token="";notice="Model disconnected"}){Text("Disconnect")}
        }
        HorizontalDivider()
        Text("Google / Colab",style=MaterialTheme.typography.titleMedium)
        Text(if(google.isBlank()) "Google account required for Colab handoff" else "Authenticated: $google")
        Button(enabled=!busy,onClick={
            try {
                val resId=context.resources.getIdentifier("default_web_client_id","string",context.packageName)
                require(resId!=0) { "Developer must configure Google OAuth and google-services.json" }
                val options=GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestEmail().requestIdToken(context.getString(resId)).build()
                busy=true; launcher.launch(GoogleSignIn.getClient(context,options).signInIntent)
            } catch(e:Exception){busy=false;notice=e.message.orEmpty()}
        }){Text("Sign in with Google")}
        TextButton(enabled=google.isNotBlank(),onClick={runCatching { FirebaseAuth.getInstance().signOut(); GoogleSignIn.getClient(context,GoogleSignInOptions.DEFAULT_SIGN_IN).signOut() };google="";notice="Google signed out"}){Text("Sign out")}
        TextButton(enabled=google.isNotBlank(),onClick={context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://colab.research.google.com/")))}){Text("Open Colab")}
        HorizontalDivider()
        Text("Galaxy",style=MaterialTheme.typography.titleMedium)
        Text("Register in Galaxy, create your API key in account settings, then verify it here.")
        OutlinedTextField(galaxy,{galaxy=it},label={Text("Galaxy instance URL")},modifier=Modifier.fillMaxWidth())
        TextButton(onClick={context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://usegalaxy.org/")))}){Text("Register or sign in to Galaxy")}
        OutlinedTextField(galaxyKey,{galaxyKey=it},label={Text("Galaxy API key")},visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
        Button(enabled=!busy,onClick={async { galaxyStatus="Verified: "+connections.verifyGalaxy(galaxy,galaxyKey);galaxyKey="";notice="Galaxy account verified." }}){Text("Verify account")}
        Text(galaxyStatus)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            TextButton(enabled=!busy,onClick={async { val workflows=connections.listGalaxyWorkflows();galaxyReply=(0 until minOf(workflows.length(),30)).mapNotNull{workflows.optJSONObject(it)}.joinToString("\n"){"${it.optString("name")} · ${it.optString("id")}"} }}){Text("List workflows")}
            TextButton(onClick={connections.disconnectGalaxy();galaxyStatus="Disconnected";galaxyReply=""}){Text("Disconnect")}
        }
        OutlinedTextField(workflowId,{workflowId=it},label={Text("Workflow ID")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(historyId,{historyId=it},label={Text("Existing history ID")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(inputs,{inputs=it},label={Text("Input map (Galaxy dataset IDs, JSON)")},modifier=Modifier.fillMaxWidth(),maxLines=5)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { Checkbox(checked=confirm,onCheckedChange={confirm=it}); Text("Approve submission to this Galaxy account using existing datasets") }
        Button(enabled=confirm && !busy,onClick={async {
            val r=connections.invokeGalaxy(workflowId,historyId,inputs);confirm=false;invokeId=r.optString("id");galaxyReply=r.toString(2);notice="Invocation submitted; this is not a completed analysis."
        }}){Text("Submit workflow")}
        OutlinedTextField(invokeId,{invokeId=it},label={Text("Invocation ID")},modifier=Modifier.fillMaxWidth())
        TextButton(enabled=!busy && invokeId.isNotBlank(),onClick={async { galaxyReply=connections.galaxyInvocation(invokeId).toString(2) }}){Text("Refresh execution state")}
        if(galaxyReply.isNotBlank()) Text(galaxyReply.take(5000),fontFamily=FontFamily.Monospace,style=MaterialTheme.typography.bodySmall)
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(notice.isNotBlank()) Text(notice,color=MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun GeneiskiWorkspacePanel(ui: StarkUiState, vm: StarkAppViewModel) {
    var section by remember { mutableStateOf("Runs") }
    var expression by remember { mutableStateOf("") }
    var exportProject by remember { mutableStateOf<ProjectItem?>(null) }
    var recipient by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal=14.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
            listOf("Runs","Artifacts","Python").forEach { TextButton(onClick={section=it}){Text(it, color=if(section==it) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)} }
        }
        if(section=="Runs") {
            LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                items(ui.jobExecutions.sortedByDescending { it.updatedAt },key={it.id}) { job ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(job.title,style=MaterialTheme.typography.titleMedium)
                            Text("${job.status} · ${job.stage} · ${job.progressPct}%")
                            LinearProgressIndicator(progress={job.progressPct.coerceIn(0,100)/100f},modifier=Modifier.fillMaxWidth())
                            Text(job.logOutput.take(900),style=MaterialTheme.typography.bodySmall)
                            ui.artifactLinks.filter{it.jobId==job.id}.forEach { link ->
                                ui.artifacts.firstOrNull{it.id==link.targetArtifactId}?.let { a -> TextButton(onClick={vm.openArtifactViewer(a)}){Text(a.title)} }
                            }
                        }
                    }
                }
            }
        } else if(section=="Artifacts") {
            LazyColumn(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                item { Text("Project artifacts",style=MaterialTheme.typography.titleMedium)
                    if(ui.finalizeZip.isFinalizing) Text("Creating project archive…")
                    if(ui.finalizeZip.resultZipName!=null) TextButton(onClick={vm.shareZipBundle(ui.finalizeZip.localZipPath,ui.finalizeZip.userEmail,ui.finalizeZip.projectName)}){Text("Share / email ${ui.finalizeZip.resultZipName}")}
                }
                items(ui.projects,key={it.id}) { p ->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                        Text(p.name,modifier=Modifier.weight(1f))
                        TextButton(onClick={vm.openManuscriptStudio(p);vm.generateManuscript()}){Text("Manuscript")}
                        TextButton(onClick={exportProject=p}){Text("ZIP")}
                    }
                }
                items(ui.artifacts,key={it.id}) { artifact ->
                    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) {
                        Text(artifact.title); Text(artifact.category,style=MaterialTheme.typography.labelSmall)
                        Row { TextButton(onClick={vm.openArtifactViewer(artifact)}){Text("Open")}; TextButton(onClick={vm.shareArtifact(artifact)}){Text("Share")} }
                    }}
                }
            }
        } else {
            Text("Local CPython console",style=MaterialTheme.typography.titleMedium)
            Text("Enter a numeric Python expression (e.g. sqrt(9) + 2**3). Arbitrary imports, shell commands and generated code require a separate approved runner.")
            OutlinedTextField(expression,{expression=it},label={Text("Python expression")},modifier=Modifier.fillMaxWidth())
            Button(enabled=expression.isNotBlank()&&!ui.isRunningTerminal,onClick={vm.runTerminalCommand("python -c "+expression);expression=""}){Text("Run locally")}
            LazyColumn { items(ui.terminalEntries,key={it.id}){e-> Text("> "+e.command,fontFamily=FontFamily.Monospace); Text(e.stdout.ifBlank{e.stderr},fontFamily=FontFamily.Monospace); Text("Exit ${e.exitCode} · ${e.mode}"); HorizontalDivider() } }
        }
    }
    exportProject?.let { p ->
        AlertDialog(onDismissRequest={exportProject=null},title={Text("Export ${p.name}")},text={Column { Text("Package this project's files and run reports locally. Share or email the generated ZIP yourself."); OutlinedTextField(recipient,{recipient=it},label={Text("Email recipient (optional)")}) }},
            confirmButton={Button(onClick={vm.openFinalizeZip(p);vm.updateFinalizeEmail(recipient);vm.toggleFinalizeSatisfied(true);vm.executeFinalizeZip();exportProject=null}){Text("Create ZIP")}},dismissButton={TextButton(onClick={exportProject=null}){Text("Cancel")}})
    }
}
