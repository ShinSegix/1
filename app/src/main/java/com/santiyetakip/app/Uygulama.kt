package com.santiyetakip.app

import android.app.Application
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.santiyetakip.app.veri.Merkez
import com.santiyetakip.app.veri.SqliteDepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class Uygulama : Application() {
    lateinit var merkez: Merkez
        private set

    override fun onCreate() {
        super.onCreate()
        merkez = Merkez(SqliteDepo(this), File(filesDir, "ekler"), arkaplanIste = { EsitlemeGorevi.iste(this) })
    }
}

/** Uygulama kapalıyken de, internet gelince bekleyen kayıtları gönderir. */
class EsitlemeGorevi : JobService() {
    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var is_: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        is_ = kapsam.launch {
            val bitti = (application as Uygulama).merkez.esitle()
            jobFinished(params, !bitti)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        is_?.cancel()
        return true
    }

    companion object {
        fun iste(context: Context) {
            val gorev = JobInfo.Builder(1, ComponentName(context, EsitlemeGorevi::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(true)
                .build()
            context.getSystemService(JobScheduler::class.java)?.schedule(gorev)
        }
    }
}
