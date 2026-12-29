package ht.wow.downloads;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.Map;

/** Tèks pati Android lan, nan 3 lang. Tèks ekran yo menm nan assets/lang.js. */
final class T {
    private static final Map<String, String[]> M = new HashMap<>();
    static {
        M.put("nolink", new String[]{"Pa gen lyen nan sa ou pataje a.", "Il n’y a pas de lien dans ce partage.", "There’s no link in what you shared."});
        M.put("close", new String[]{"Fèmen navigatè a", "Fermer le navigateur", "Close the browser"});
        M.put("reload", new String[]{"Rechaje paj la", "Recharger la page", "Reload the page"});
        M.put("search", new String[]{"Chèche oswa mete yon lyen", "Chercher ou mettre un lien", "Search or enter a link"});
        M.put("askimg", new String[]{"Telechaje imaj sa a?", "Télécharger cette image ?", "Download this image?"});
        M.put("get", new String[]{"Telechaje", "Télécharger", "Download"});
        M.put("no", new String[]{"Non", "Non", "No"});
        M.put("tip", new String[]{"Pou yon imaj: peze sou li epi kenbe.", "Pour une image : gardez le doigt dessus.", "For an image: press and hold it."});
        M.put("first", new String[]{"Louvri yon videyo dabò, epi peze Telechaje.", "Ouvrez d’abord une vidéo, puis touchez Télécharger.", "Open a video first, then tap Download."});
        M.put("video", new String[]{"Videyo", "Vidéo", "Video"});
        M.put("music", new String[]{"Mizik", "Musique", "Music"});
        M.put("image", new String[]{"Imaj", "Image", "Image"});
        M.put("best", new String[]{"pi bon kalite", "meilleure qualité", "best quality"});
        M.put("what", new String[]{"Kisa ou vle telechaje?", "Que voulez-vous télécharger ?", "What do you want to download?"});
        M.put("perm", new String[]{"Bay aplikasyon an pèmisyon, epi peze Telechaje ankò.", "Donnez l’autorisation, puis touchez encore Télécharger.", "Allow access, then tap Download again."});
        M.put("begun", new String[]{"Telechajman an kòmanse", "Le téléchargement a commencé", "Download started"});
        M.put("nofile", new String[]{"Nou pa jwenn fichye a.", "Fichier introuvable.", "We can’t find the file."});
        M.put("share", new String[]{"Pataje", "Partager", "Share"});
        M.put("noapp", new String[]{"Pa gen aplikasyon ki ka louvri fichye sa a.", "Aucune application ne peut ouvrir ce fichier.", "No app can open this file."});
        M.put("badlink", new String[]{"Mete yon lyen ki bon.", "Mettez un lien valide.", "Enter a valid link."});
        M.put("nocopy", new String[]{"Ou poko kopye okenn lyen.", "Vous n’avez pas encore copié de lien.", "You haven’t copied a link yet."});
        M.put("updates", new String[]{"Nouvo vèsyon", "Nouvelles versions", "New versions"});
        M.put("newver", new String[]{"Gen yon nouvo vèsyon Wow Downloads", "Nouvelle version de Wow Downloads", "New version of Wow Downloads"});
        M.put("newtap", new String[]{"Vèsyon # pare. Peze la pou mete l ajou.", "La version # est prête. Touchez ici pour mettre à jour.", "Version # is ready. Tap here to update."});
        M.put("channel", new String[]{"Telechajman", "Téléchargements", "Downloads"});
        M.put("many", new String[]{"# telechajman ap fèt", "# téléchargements en cours", "# downloads in progress"});
        M.put("preparing", new String[]{"Ap prepare…", "Préparation…", "Getting ready…"});
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ui", Context.MODE_PRIVATE); }

    /** Vid si moun nan poko chwazi lang. */
    static String chosen(Context c) { return prefs(c).getString("lang", ""); }

    static void set(Context c, String l) {
        if ("ht".equals(l) || "fr".equals(l) || "en".equals(l)) prefs(c).edit().putString("lang", l).apply();
    }

    static String s(Context c, String key) {
        String l = chosen(c);
        String[] v = M.get(key);
        return v == null ? key : v["fr".equals(l) ? 1 : "en".equals(l) ? 2 : 0];
    }
    private T() { }
}
