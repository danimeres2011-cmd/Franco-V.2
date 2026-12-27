package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.widget.*

private val ELEMENTOS = "H Hidrógeno 1.008;He Helio 4.0026;Li Litio 6.94;Be Berilio 9.0122;B Boro 10.81;C Carbono 12.011;N Nitrógeno 14.007;O Oxígeno 15.999;F Flúor 18.998;Ne Neón 20.180;Na Sodio 22.990;Mg Magnesio 24.305;Al Aluminio 26.982;Si Silicio 28.085;P Fósforo 30.974;S Azufre 32.06;Cl Cloro 35.45;Ar Argón 39.95;K Potasio 39.098;Ca Calcio 40.078;Sc Escandio 44.956;Ti Titanio 47.867;V Vanadio 50.942;Cr Cromo 51.996;Mn Manganeso 54.938;Fe Hierro 55.845;Co Cobalto 58.933;Ni Níquel 58.693;Cu Cobre 63.546;Zn Zinc 65.38;Ga Galio 69.723;Ge Germanio 72.630;As Arsénico 74.922;Se Selenio 78.971;Br Bromo 79.904;Kr Kriptón 83.798;Rb Rubidio 85.468;Sr Estroncio 87.62;Y Itrio 88.906;Zr Circonio 91.224;Nb Niobio 92.906;Mo Molibdeno 95.95;Tc Tecnecio [97];Ru Rutenio 101.07;Rh Rodio 102.91;Pd Paladio 106.42;Ag Plata 107.87;Cd Cadmio 112.41;In Indio 114.82;Sn Estaño 118.71;Sb Antimonio 121.76;Te Telurio 127.60;I Yodo 126.90;Xe Xenón 131.29;Cs Cesio 132.91;Ba Bario 137.33;La Lantano 138.91;Ce Cerio 140.12;Pr Praseodimio 140.91;Nd Neodimio 144.24;Pm Prometio [145];Sm Samario 150.36;Eu Europio 151.96;Gd Gadolinio 157.25;Tb Terbio 158.93;Dy Disprosio 162.50;Ho Holmio 164.93;Er Erbio 167.26;Tm Tulio 168.93;Yb Iterbio 173.05;Lu Lutecio 174.97;Hf Hafnio 178.49;Ta Tantalio 180.95;W Wolframio 183.84;Re Renio 186.21;Os Osmio 190.23;Ir Iridio 192.22;Pt Platino 195.08;Au Oro 196.97;Hg Mercurio 200.59;Tl Talio 204.38;Pb Plomo 207.2;Bi Bismuto 208.98;Po Polonio [209];At Astato [210];Rn Radón [222];Fr Francio [223];Ra Radio [226];Ac Actinio [227];Th Torio 232.04;Pa Protactinio 231.04;U Uranio 238.03;Np Neptunio [237];Pu Plutonio [244];Am Americio [243];Cm Curio [247];Bk Berkelio [247];Cf Californio [251];Es Einstenio [252];Fm Fermio [257];Md Mendelevio [258];No Nobelio [259];Lr Laurencio [266];Rf Rutherfordio [267];Db Dubnio [268];Sg Seaborgio [269];Bh Bohrio [270];Hs Hasio [269];Mt Meitnerio [278];Ds Darmstatio [281];Rg Roentgenio [282];Cn Copernicio [285];Nh Nihonio [286];Fl Flerovio [289];Mc Moscovio [290];Lv Livermorio [293];Ts Teneso [294];Og Oganesón [294]".split(";").map { it.split(" ") }
private val EXCEPCIONES = setOf(24, 29, 41, 42, 44, 45, 46, 47, 57, 58, 64, 78, 79, 89, 90, 91, 92, 93, 96, 103, 110, 111)

private fun posicion(z: Int): Pair<Int, Int> = when (z) {
    1 -> 0 to 0
    2 -> 0 to 17
    in 3..4 -> 1 to z - 3
    in 5..10 -> 1 to z + 7
    in 11..12 -> 2 to z - 11
    in 13..18 -> 2 to z - 1
    in 19..36 -> 3 to z - 19
    in 37..54 -> 4 to z - 37
    in 55..56 -> 5 to z - 55
    in 57..71 -> 7 to z - 55
    in 72..86 -> 5 to z - 69
    in 87..88 -> 6 to z - 87
    in 89..103 -> 8 to z - 87
    else -> 6 to z - 101
}

private fun configuracion(z: Int): String {
    var quedan = z
    val partes = mutableListOf<String>()
    for (capa in "1s 2s 2p 3s 3p 4s 3d 4p 5s 4d 5p 6s 4f 5d 6p 7s 5f 6d 7p".split(" ")) {
        if (quedan <= 0) break
        val cabe = when (capa.last()) { 's' -> 2; 'p' -> 6; 'd' -> 10; else -> 14 }
        partes.add(capa + minOf(cabe, quedan))
        quedan -= cabe
    }
    return partes.joinToString(" ")
}

fun Activity.tablaPeriodica(alElegir: (String) -> Unit) {
    val celdas = Array(9) { arrayOfNulls<Int>(18) }
    for (z in 1..118) { val (f, c) = posicion(z); celdas[f][c] = z }
    val tabla = TableLayout(this)
    var dialogo: AlertDialog? = null
    for (fila in celdas) {
        val linea = TableRow(this)
        for (z in fila) {
            if (z == null) { linea.addView(TextView(this)); continue }
            val e = ELEMENTOS[z - 1]
            val boton = Button(this)
            boton.isAllCaps = false
            boton.text = "$z\n${e[0]}"
            boton.setOnClickListener {
                val nota = if (z in EXCEPCIONES) "\n(Este elemento es una excepción a la regla de llenado.)" else ""
                AlertDialog.Builder(this).setTitle(e[1] + " (" + e[0] + ")")
                    .setMessage("Número atómico: $z\nMasa atómica: ${e[2]}\nConfiguración según la regla de llenado: ${configuracion(z)}$nota")
                    .setPositiveButton("Añadir a la molécula") { _, _ -> dialogo?.dismiss(); alElegir(e[0]) }
                    .setNegativeButton("Cerrar", null).show()
            }
            linea.addView(boton, TableRow.LayoutParams(150, 160))
        }
        tabla.addView(linea)
    }
    val horizontal = HorizontalScrollView(this)
    horizontal.addView(tabla)
    val vertical = ScrollView(this)
    vertical.addView(horizontal)
    dialogo = AlertDialog.Builder(this).setTitle("Tabla periódica").setView(vertical).setNegativeButton("Cerrar", null).show()
}
