package dev.canto

import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope

/** [Syncing] as Swift can make it. */
fun startSyncing(google: Google, device: String, cache: SyncCache, store: SyncStore, onState: (SyncState) -> Unit) =
    Syncing(MainScope(), Syncer(GoogleDrive(google), device, cache, store, Dispatchers.Default), { Clock.System.now().toEpochMilliseconds() }, onState)
