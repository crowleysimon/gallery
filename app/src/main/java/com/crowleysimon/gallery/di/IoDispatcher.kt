package com.crowleysimon.gallery.di

import javax.inject.Qualifier

/** The dispatcher for blocking MediaStore reads; tests replace it with a test dispatcher. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher
