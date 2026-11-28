import com.fleditor.core.*;
import java.nio.file.*;
import java.util.*;
public class Test {
    static void dump(String t, int[] v) { System.out.println(t + " " + Arrays.toString(v)); }
    public static void main(String[] a) throws Exception {
        byte[] fe = Files.readAllBytes(Paths.get(a[0])), fm = Files.readAllBytes(Paths.get(a[1]));
        EditBin e = EditBin.open(fe); MlBin m = MlBin.open(fm);
        System.out.println("EDIT players=" + e.playerCount() + " ML players=" + m.playerCount() + " start=0x" + Integer.toHexString(m.tableStart()) + " title=" + m.title());
        System.out.println("roundtrip edit=" + Arrays.equals(fe, e.save()) + " ml=" + Arrays.equals(fm, m.save()));
        Map<Integer,Integer> map = e.idMap();
        for (int i = 0; i < m.playerCount(); i++) {
            Integer ei = map.get(m.playerId(i));
            if (ei != null && (e.name(ei).equals("MICHU") || e.name(ei).equals("DEL GROSSO"))) {
                StringBuilder sb = new StringBuilder(e.name(ei) + " ml#" + i + ": ");
                for (Abilities.F f : Abilities.LIST) sb.append(f.name).append('=').append(m.ability(i, f.off)).append(' ');
                System.out.println(sb);
            }
        }
        // edit test
        int idx = -1; for (int i = 0; i < m.playerCount(); i++) { Integer ei = map.get(m.playerId(i)); if (ei != null && e.name(ei).equals("MICHU")) idx = i; }
        m.setAbility(idx, 2, 99); m.setAbility(idx, 3, 90);
        MlBin m2 = MlBin.open(m.save());
        System.out.println("after edit Serang=" + m2.ability(idx, 2) + " Bertahan=" + m2.ability(idx, 3) + " Kontrol=" + m2.ability(idx, 24));
    }
}
