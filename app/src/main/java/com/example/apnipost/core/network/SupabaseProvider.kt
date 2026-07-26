package com.example.apnipost.core.network

import com.example.apnipost.core.constants.AppConfig
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.functions.Functions

/**
 * Single Supabase client for the whole application.
 *
 * Responsibilities:
 * - Create one client instance
 * - Configure PostgREST
 * - Configure Edge Functions
 *
 * No repositories or business logic here.
 */
object SupabaseProvider {

    val client = createSupabaseClient(
        supabaseUrl = AppConfig.supabaseUrl,
        supabaseKey = AppConfig.supabaseAnonKey
    ) {

        install(Postgrest)

        install(Functions)
    }
}