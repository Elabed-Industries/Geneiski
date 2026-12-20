package app.eddy.browser.biotech

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object GeneiskiProjectArchive {
    suspend fun create(context:Context,projectId:String,projectName:String,artifacts:List<ArtifactItem>,sessions:List<WorkSession>,jobs:List<JobExecutionItem>): FinalizeApiResult = withContext(Dispatchers.IO) {
        val root=File(context.filesDir,"stark_artifacts").canonicalFile
        val bundles=File(context.filesDir,"stark_bundles").apply{mkdirs()}.canonicalFile
        val safe=projectName.replace(Regex("[^A-Za-z0-9._-]"),"_").take(60).ifBlank{"project"}
        val output=File(bundles,"${safe}_${UUID.randomUUID().toString().take(8)}.zip")
        val manifest=JSONArray()
        val entries=mutableListOf<String>()
        try {
            ZipOutputStream(output.outputStream().buffered()).use { zip ->
                fun text(name:String,value:String) {
                    zip.putNextEntry(ZipEntry(name));zip.write(value.toByteArray(Charsets.UTF_8));zip.closeEntry();entries+=name
                }
                sessions.filter{it.projectId==projectId}.forEachIndexed { i,s ->
                    text("sessions/chat_$i.md",s.messages.joinToString("\n\n"){"## ${it.role}\n"+it.content})
                }
                jobs.filter{it.projectId==projectId}.forEachIndexed { i,j ->
                    text("runs/run_$i.json",JSONObject().put("id",j.id).put("title",j.title).put("status",j.status).put("stage",j.stage).put("log",j.logOutput).toString(2))
                }
                artifacts.filter{it.projectId==projectId}.forEachIndexed{ i,a ->
                    val name=a.title.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"),"_").take(100).ifBlank{"artifact"}
                    val file=a.localFilePath?.let{File(it).canonicalFile}
                    if(file != null && file.isFile && (file.path.startsWith(root.path+File.separator)||file.path.startsWith(bundles.path+File.separator)) && a.category != "ZIP Bundle"){
                        val entry="artifacts/${i}_$name";zip.putNextEntry(ZipEntry(entry));file.inputStream().use{it.copyTo(zip,64*1024)};zip.closeEntry();entries+=entry
                        manifest.put(JSONObject().put("artifact",a.id).put("entry",entry).put("category",a.category))
                    } else if(a.chartRef!=null) {
                        text("figures/${i}_chart.json",a.chartRef.plotlyJson);manifest.put(JSONObject().put("artifact",a.id).put("entry",entries.last()))
                    } else if(a.previewMarkdown.isNotBlank()) text("artifacts/${i}_preview.md",a.previewMarkdown)
                }
                text("manifest.json",JSONObject().put("project_id",projectId).put("project_name",projectName).put("included_artifacts",manifest).put("entries",JSONArray(entries)).toString(2))
            }
            FinalizeApiResult(output.name,"",output.absolutePath,false,"Saved locally; choose Share to email or save",entries)
        } catch(e:Exception){output.delete();throw e}
    }
}
