package com.zeljkobilbija001.autopistainfo;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Stanje na putu za jedan španski autoput: udesi, kolone, zatvaranja i radovi DGT (Dirección General de Tráfico,
 * NAP „Incidencias DGT DATEX2 v3.7“, CC BY – navesti „DGT“) preko našeg posrednika (/es). Posrednik vesti već smešta
 * na naše autoputeve ("ES-A-7") sa koordinatama. Katalonija i Baskija nisu u izvoru DGT.
 */
public final class StanjeNaPutu {

    public interface Odgovor {
        /** Poziva se na glavnoj niti; null ako podaci nisu stigli. */
        void stiglo(List<Dogadjaj> dogadjaji);
    }

    private static final String ES = "https://evis-posrednik.zeljkobilbija.workers.dev/es?put=";
    private static final ExecutorService NIT = Executors.newSingleThreadExecutor();

    private StanjeNaPutu() { }

    /** Izvor (DGT) postoji za sve španske autoputeve (bez delova u Kataloniji i Baskiji). */
    public static boolean podrzan(String autoputId) {
        return autoputId != null && autoputId.startsWith("ES-");
    }

    public static void ucitaj(Context c, String autoput, Odgovor odgovor) {
        Context app = c.getApplicationContext();
        Handler glavna = new Handler(Looper.getMainLooper());
        NIT.execute(() -> {
            List<Dogadjaj> l;
            try {
                l = preuzmi(app, autoput);
            } catch (Exception e) {
                l = null;
            }
            List<Dogadjaj> konacno = l;
            glavna.post(() -> odgovor.stiglo(konacno));
        });
    }

    /**
     * Preuzimanje na tekućoj niti (i za proveru u pozadini). Najnovija poruka ide prva bez obzira
     * na važnost (važnost pokazuje boja), poruke bez vremena na kraj; isto vreme: važnija prva.
     */
    public static List<Dogadjaj> preuzmi(Context c, String autoput) throws Exception {
        if (!podrzan(autoput)) return new ArrayList<>();
        Autoput ap = Autoputevi.poId(autoput);
        Podaci p = c == null || ap == null ? null : Podaci.za(c, ap);
        List<Dogadjaj> l = new ArrayList<>(Dogadjaj.izCh(get(ES + autoput), p));
        Collections.sort(l, (a, b) -> a.pocetak != b.pocetak ? Long.compare(b.pocetak, a.pocetak)
                : Integer.compare(a.vrsta, b.vrsta));
        return l;
    }

    private static String get(String adresa) throws Exception {
        HttpURLConnection v = (HttpURLConnection) new URL(adresa).openConnection();
        v.setConnectTimeout(10000);
        v.setReadTimeout(20000);
        v.setRequestProperty("User-Agent", "AutopistaInfo-Android");
        v.setRequestProperty("Accept", "application/json");
        try {
            if (v.getResponseCode() != 200) throw new Exception("HTTP " + v.getResponseCode());
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(v.getInputStream(), StandardCharsets.UTF_8))) {
                String red;
                while ((red = r.readLine()) != null) sb.append(red).append('\n');
            }
            return sb.toString();
        } finally {
            v.disconnect();
        }
    }
}
