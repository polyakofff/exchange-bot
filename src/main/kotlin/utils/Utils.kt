package org.example.utils

fun normalize(str: String): String {
    return str.trim()
        .replace('Ё', 'Е')
        .replace('ё', 'е')
        .lowercase()
}