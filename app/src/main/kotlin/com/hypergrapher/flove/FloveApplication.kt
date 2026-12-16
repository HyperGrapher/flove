package com.hypergrapher.flove

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/** Keep [onCreate] free of heavy work: cold start on the Galaxy S7 Edge must stay under 2 seconds. */
@HiltAndroidApp
class FloveApplication : Application()
