package com.xdynamicisland.app.features

import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Free, keyless lookups for current information: news headlines and weather. Call off the main thread. */
object LiveSearch {
    private val current = Regex(
        "\\b(latest|news|today|tonight|yesterday|tomorrow|current|currently|now|recent|score|scores|match|" +
            "price|rate|won|winner|president|governor|weather|temperature|live|this (week|month|year)|20\\d\\d)\\b",
        RegexOption.IGNORE_CASE
    )

    /** Returns facts to help answer [question], or null when none are needed or found. */
    fun lookup(question: String): String? {
        if (!current.containsMatchIn(question)) return null
        return try {
            if (Regex("\\b(weather|temperature)\\b", RegexOption.IGNORE_CASE).containsMatchIn(question)) {
                weather(question)
            } else {
                headlines(question)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun headlines(question: String): String? {
        val xml = get("https://news.google.com/rss/search?hl=en-NG&gl=NG&ceid=NG:en&q=" + Uri.encode(question))
        val items = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).take(6).map {
            val item = it.groupValues[1]
            "- " + tag(item, "title") + " (" + tag(item, "pubDate") + ")"
        }.toList()
        return if (items.isEmpty()) null else "News headlines:\n" + items.joinToString("\n")
    }

    private fun weather(question: String): String? {
        val city = Regex("\\b(?:in|at|for) ([a-zA-Z .'-]+?)(?: today| tomorrow| now| right now)?\\??$", RegexOption.IGNORE_CASE)
            .find(question.trim())?.groupValues?.get(1) ?: "Lagos"
        val place = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + Uri.encode(city)))
            .optJSONArray("results")?.optJSONObject(0) ?: return null
        val data = JSONObject(
            get(
                "https://api.open-meteo.com/v1/forecast?current=temperature_2m,precipitation,wind_speed_10m" +
                    "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&forecast_days=2&timezone=auto" +
                    "&latitude=" + place.getDouble("latitude") + "&longitude=" + place.getDouble("longitude")
            )
        )
        return "Weather for " + place.getString("name") + " from Open-Meteo, in Celsius and km/h. Now: " +
            data.getJSONObject("current") + " Today and tomorrow: " + data.getJSONObject("daily")
    }

    private fun tag(xml: String, name: String) =
        Regex("<$name>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1).orEmpty()
            .replace("&apos;", "'").replace("&#39;", "'").replace("&quot;", "\"")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    private fun get(address: String): String {
        val c = URL(address).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 7000
            c.readTimeout = 7000
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
