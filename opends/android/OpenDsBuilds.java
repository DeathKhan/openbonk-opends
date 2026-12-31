// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.*;

/** Stable game IDs only. Neither shared text nor localized gear names can issue game commands. */
final class OpenDsBuilds {
    static final int CORE=0, PREFERRED=1, BACKUP=2, OTHER=3, CONFLICT=4;
    static final String[] ROLES={"Required","Preferred","Alternative"};
    static final class Plan {
        String name, hero="";
        final LinkedHashMap<String,Integer> gear=new LinkedHashMap<>();
        Plan(String name){this.name=name;}
        Plan copy(String title) {
            Plan b=new Plan(title);b.hero=hero;b.gear.putAll(gear);return b;
        }
        void add(int role,String group,String names) {
            for(String n:names.split(" "))if(!n.isEmpty())gear.put(group+"/"+n,role);
        }
        String export() {
            StringBuilder out=new StringBuilder("OpenDS/1|").append(name).append('|').append(hero);
            for(Map.Entry<String,Integer> e:gear.entrySet())out.append('|').append(e.getValue()).append(':').append(e.getKey());
            return out.toString();
        }
    }
    static final Set<String> IDS=new LinkedHashSet<>();
    static final String[] HEROES={"","Fox","Calcium","TonyMcZoom","Dicehead","Amog","Athena","Noelle","Megachad","Ninja","Robinette","Birdo","Cl4nk","Spaceman","SirOofie","Bandit","Monke","Bush","Vlad","Ogre","Roberto","SirChadwell"};
    static {
        // Stable IDs supported by the port. Availability is checked against the current game separately.
        for(String key:"FireStaff Bone Sword Revolver Aura Axe Bow Aegis LightningStaff Flamewalker Rockets Bananarang Tornado Dexecutioner Sniper Frostwalker SpaceNoodle DragonsBreath Chunkers Mine PoisonFlask BlackHole Katana BloodMagic BluetoothDagger Dice HeroSword CorruptSword Shotgun Scythe".split(" "))IDS.add("weapon/"+key);
        for(String key:"Damage Agility Cooldown Quantity Knockback Armor Health Regeneration Size ProjectileSpeed Duration Evasion Attraction Luck Xp Golden Precision Shield Blood Thorns Bounce Cursed Silver Balance Chaos Gambler Hoarder".split(" "))IDS.add("tome/"+key);
        for(String key:"Key Beer SpikyShield Bonker SlipperyRing CowardsCloak GymSauce Battery PhantomShroud ForbiddenJuice DemonBlade GrandmasSecretTonic GiantFork MoldyCheese GoldenSneakers SpicyMeatball Chonkplate LightningOrb IceCube DemonicBlood DemonicSoul BeefyRing Dragonfire GoldenGlove GoldenShield ZaWarudo OverpoweredLamp Feathers Ghost SluttyCannon TurboSocks ShatteredWisdom EchoShard SuckyMagnet Backpack Clover Campfire Rollerblades Skuleg EagleClaw Scarf Anvil Oats CursedDoll EnergyCore ElectricPlug BobDead SoulHarvester Mirror JoesDagger WeebHeadset SpeedBoi Gasmask ToxicBarrel HolyBook BrassKnuckles IdleJuice Kevin Borgar Medkit GamerGoggles UnstableTransfusion BloodyCleaver CreditCardRed CreditCardGreen BossBuster LeechingCrystal TacticalGlasses Cactus CageKey IceCrystal TimeBracelet GloveLightning GlovePoison GloveBlood GloveCurse GlovePower Wrench Beacon GoldenRing QuinsMask CryptKey OldMask Snek Pot BobsLantern Pumpkin WizardsHat".split(" "))IDS.add("item/"+key);
    }
    static boolean validName(String name) {
        return name!=null && !name.trim().isEmpty() && name.length()<=32 && !name.matches("(?s).*[|\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}].*");
    }
    static Plan parse(String value) {
        if(value==null || value.length()>8192)return null;
        String[] fields=value.trim().split("\\|",-1);
        if(fields.length<3 || !fields[0].equals("OpenDS/1") || !validName(fields[1]) ||
                !Arrays.asList(HEROES).contains(fields[2]))return null;
        Plan b=new Plan(fields[1].trim());b.hero=fields[2];
        for(int i=3;i<fields.length;i++) {
            String part=fields[i];
            if(part.length()<3 || part.charAt(1)!=':' || part.charAt(0)<'0' || part.charAt(0)>'2')return null;
            String id=part.substring(2);
            if(!IDS.contains(id) || b.gear.containsKey(id))return null;
            b.gear.put(id,part.charAt(0)-'0');
        }
        return b;
    }
    static Plan fromRun(String gear,String name) {
        Plan b=new Plan(name);
        for(String line:gear.split("\n")) {
            String[] pair=line.split("  +",2);
            if(pair.length!=2)continue;
            String id=(pair[1].startsWith("×")?"item/":IDS.contains("weapon/"+pair[0])?"weapon/":"tome/")+pair[0];
            if(IDS.contains(id))b.gear.put(id,id.startsWith("item/")?PREFERRED:CORE);
        }
        return b;
    }
    private static Plan preset(String name,String hero,String weapons,String tomes,String items,String support,String backup) {
        Plan b=new Plan(name);b.hero=hero;
        b.add(CORE,"weapon",weapons);b.add(CORE,"tome",tomes);b.add(CORE,"item",items);
        for(String s:support.split(" "))if(!s.isEmpty())b.gear.put(s,PREFERRED);
        for(String s:backup.split(" "))if(!s.isEmpty())b.gear.put(s,BACKUP);
        return b;
    }
    static List<Plan> presets(){
        return Arrays.asList(
          preset("Projectile Storm","Fox","FireStaff","Quantity Cooldown","","weapon/LightningStaff tome/Damage item/Backpack","weapon/Bow tome/ProjectileSpeed"),
          preset("Ricochet","Calcium","Bone","Quantity Cooldown","","weapon/BluetoothDagger weapon/Revolver tome/Precision tome/Damage","weapon/LightningStaff"),
          preset("Critical Strike","Dicehead","Dice","Precision Damage","","weapon/Katana tome/Quantity tome/Cooldown","weapon/Revolver tome/Luck"),
          preset("Poison Chain","Amog","PoisonFlask BlackHole","Size Cooldown","MoldyCheese","weapon/Frostwalker weapon/Katana tome/Quantity tome/Xp item/GlovePoison item/OverpoweredLamp","tome/ProjectileSpeed"),
          preset("Area Control","Noelle","Frostwalker BlackHole","Size Duration","","weapon/Aura tome/Cooldown tome/Quantity item/IceCrystal","weapon/Tornado tome/Damage"),
          preset("Thorns","Athena","Aegis","Armor Thorns","SpikyShield","item/Cactus item/Kevin tome/Blood tome/Health","tome/Regeneration"),
          preset("Glass Cannon","Ninja","Katana","Damage Precision","","weapon/Dexecutioner tome/Quantity tome/Cooldown","weapon/Dice tome/Chaos"),
          preset("Shield Tank","Athena","Aegis","Armor Shield","","tome/Health tome/Regeneration weapon/Aura item/SpikyShield","tome/Blood weapon/Frostwalker"),
          preset("Silver Farm","","","Silver Xp","","tome/Luck tome/Attraction item/SuckyMagnet","tome/Damage tome/Cooldown"),
          preset("Tony’s Tier 3","TonyMcZoom","BluetoothDagger","Xp Quantity","","weapon/Aura weapon/Katana tome/Precision tome/Luck","weapon/Dice weapon/Revolver tome/Damage"));
    }
    static String display(String id) {
        String s=id.substring(id.indexOf('/')+1);
        if(s.equals("BluetoothDagger"))return "Wireless Dagger";
        if(s.equals("Xp"))return "XP";
        if(s.equals("FireStaff"))return "Firestaff";
        if(s.equals("GlovePoison"))return "Moldy Gloves";
        return s.replaceAll("([a-z])([A-Z])","$1 $2");
    }
    static final class Note {
        final int role;final String text;
        Note(int role,String text){this.role=role;this.text=text;}
    }
    // A weapon roll is evaluated using its actual modifiers. A new weapon has potential stats only.
    static final Map<String,String> STATS=new LinkedHashMap<>();
    static {
        for(String s:("Quantity:Projectiles Cooldown:AttackSpeed Precision:CritChance Damage:DamageMultiplier "+
                "Size:SizeMultiplier Duration:DurationMultiplier ProjectileSpeed:ProjectileSpeedMultiplier "+
                "Shield:Shield Armor:Armor Health:MaxHealth Thorns:Thorns Regeneration:HealthRegen Blood:Lifesteal "+
                "Xp:XpIncreaseMultiplier Silver:SilverIncreaseMultiplier Luck:Luck Attraction:PickupRange").split(" ")) {
            String[] p=s.split(":");STATS.put("tome/"+p[0],p[1]);
        }
    }
    private static String benefit(String key) {
        switch(key) {
            case "tome/Quantity":return "More projectiles";
            case "tome/Cooldown":return "Faster attacks";
            case "tome/Size":return "Wider coverage";
            case "tome/Damage":return "More damage";
            case "tome/Precision":return "More critical hits";
            case "tome/ProjectileSpeed":return "Faster projectiles";
            case "tome/Armor":return "More armor";
            case "tome/Shield":return "More shield";
            case "tome/Health":return "More health";
            case "tome/Regeneration":return "Health recovery";
            case "tome/Silver":return "Extra silver";
            case "tome/Xp":return "Faster leveling";
            case "tome/Luck":return "More luck";
            case "tome/Thorns":return "Retaliation";
            case "tome/Duration":return "Longer effects";
            case "tome/Blood":return "Lifesteal";
            case "item/MoldyCheese":return "Poison on hit";
            default:return "";
        }
    }
    static Note advise(Plan plan,String record) {
        if(plan==null || plan.gear.isEmpty() || record==null || record.isEmpty())return null;
        String[] lines=record.split("\n",-1), fields=lines[0].split("\t",-1);
        if(fields.length<2 || !IDS.contains(fields[0]))return null;
        String id=fields[0], group=id.substring(0,id.indexOf('/')+1);
        boolean held=!fields[1].isEmpty();
        int role=plan.gear.getOrDefault(id,OTHER);
        String[] run=lines.length>=5?lines[1].split("\t",-1):new String[0];
        boolean live=run.length==3;
        Set<String> owned=live?words(lines[2]):Collections.emptySet();
        Set<String> pool=live?words(lines[3]):Collections.emptySet();
        Set<String> stats=live?words(lines[4]):Collections.emptySet();
        String needed=null;int missing=0;
        if(live && !held && !group.equals("item/") && role!=CORE) {
            for(String target:plan.gear.keySet())if(plan.gear.get(target)==CORE && target.startsWith(group) &&
                    !owned.contains(target) && pool.contains(target)) {
                if(needed==null)needed=target;
                missing++;
            }
            String available=run[group.equals("weapon/")?1:2];
            if(missing>0 && available.matches("[0-9]") && Integer.parseInt(available)<=missing)
                return new Note(CONFLICT,"Save a slot for "+display(needed));
        }
        String stat="";
        for(String target:plan.gear.keySet())if(plan.gear.get(target)!=BACKUP && stats.contains(STATS.get(target))) {
            stat=benefit(target);if(!stat.isEmpty())break;
        }
        String reason=group.equals("weapon/") && held?stat:benefit(id);
        if(role==CORE) {
            if(!reason.isEmpty())return new Note(CORE,"Core · "+reason);
            if(live && !plan.hero.isEmpty() && plan.hero.equals(run[0]) && held && group.equals("weapon/"))
                return new Note(CORE,"Core weapon for "+display(plan.hero));
            return new Note(CORE,held?"Upgrades core gear":"Core "+group.substring(0,group.length()-1));
        }
        if(role==PREFERRED)return new Note(PREFERRED,reason.isEmpty()?"Preferred "+group.substring(0,group.length()-1):"Preferred · "+reason);
        if(role==BACKUP)return new Note(BACKUP,reason.isEmpty()?"Alternative pick":"Backup · "+reason);
        if(!stat.isEmpty() && held && group.equals("weapon/"))return new Note(PREFERRED,"Supports · "+stat);
        if(live && !plan.hero.isEmpty() && !plan.hero.equals(run[0]) && held && group.equals("weapon/"))
            return new Note(OTHER,"Outside "+display(plan.hero)+"’s plan");
        return new Note(OTHER,reason.isEmpty()?"Outside this build":"Off plan · "+reason);
    }
    private static Set<String> words(String s){return new HashSet<>(Arrays.asList(s.split(" ")));}
}
