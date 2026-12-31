// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.math.BigDecimal;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Optional presentation data. Never used to identify or submit a command. */
final class OpenDsOfferInfo {
    private static final Pattern CHANGE=Pattern.compile(
        "(?m)^([^:\\n]+:[ \\t]*)([+-]?\\d+(?:[.,]\\d+)?)(%|s|x|×)?[ \\t]*→[ \\t]*([+-]?\\d+(?:[.,]\\d+)?)(%|s|x|×)?$");
    final String detail, shared;

    final int role;
    OpenDsOfferInfo(String record,String level,OpenDsBuilds.Plan plan) {
        OpenDsBuilds.Note note=OpenDsBuilds.advise(plan,record);
        role=note==null?OpenDsBuilds.OTHER:note.role;
        if(record!=null && record.contains("\n"))record=record.substring(0,record.indexOf('\n'));
        String[] parts=record==null?new String[0]:record.split("\t",-1);
        String match="";
        if(parts.length>=2 && !parts[0].isEmpty()) {
            if(parts[1].matches("[1-9][0-9]*")) {
                String held=parts[0].startsWith("item/")?"Owned ×"+parts[1]:"Equipped Lv "+parts[1];
                level=level.isEmpty() || level.matches("(?i)(?:lv[ l]?|level)[. ]*\\d+")?held:level+" · "+held;
            }
            if(parts.length>=4 && !parts[2].isEmpty() && !parts[3].isEmpty()) {
                match="Shares "+parts[2]+" with "+parts[3];
                int extra=0;
                for(int i=4;i+1<parts.length;i+=2)if(parts[2].equals(parts[i]))extra++;
                if(extra>0)match+=" +"+extra;
            }
        }
        detail=level;
        shared=note==null?match:note.text;
    }

    static String deltas(String text) {
        Matcher m=CHANGE.matcher(text);
        StringBuffer out=new StringBuffer();
        while(m.find()) {
            if(!java.util.Objects.equals(m.group(3),m.group(5)))continue;
            String a=m.group(2), b=m.group(4);
            if((a.contains(",") && b.contains(".")) || (b.contains(",") && a.contains(".")))continue;
            BigDecimal delta=new BigDecimal(b.replace(',','.')).subtract(new BigDecimal(a.replace(',','.')));
            if(delta.signum()==0)continue;
            String value=delta.stripTrailingZeros().toPlainString();
            if(a.contains(",") || b.contains(","))value=value.replace('.',',');
            String unit="%".equals(m.group(3))?(delta.abs().compareTo(BigDecimal.ONE)==0?" pt":" pts"):m.group(3)==null?"":m.group(3);
            m.appendReplacement(out,Matcher.quoteReplacement(m.group()+" ("+(delta.signum()>0?"+":"")+value+unit+")"));
        }
        m.appendTail(out);
        return out.toString();
    }
}
