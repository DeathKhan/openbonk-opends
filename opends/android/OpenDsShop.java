// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.ArrayList;
import java.util.List;

/** Each product owns the transactions that follow it in the same Unity snapshot. */
final class OpenDsShop {
    static final int ENTRY=70, OPEN=72, BACK=OpenDsOffers.MENU_BACK;
    static final class Item {
        final int index;
        final String name, level, description, price;
        final boolean locked;
        int buy=-1, refund=-1;

        Item(int index,String[] fields) {
            this.index=index;
            name=fields[0];
            locked=!fields[1].equals("open");
            level=locked?"":fields[2];
            description=locked && name.equals("??")?"":fields[3];
            price=locked?"":fields[4];
        }
    }
    final List<Item> items=new ArrayList<>();
    int back=-1;
    String balance="";

    OpenDsShop(int[] kinds,String[] names) {
        Item item=null;
        for(int i=0;i<Math.min(kinds.length,names.length);i++) {
            if(kinds[i]==ENTRY) {
                String[] fields=names[i].split("\t",-1);
                item=fields.length==5 && !fields[0].isEmpty()?new Item(i,fields):null;
                if(item!=null)items.add(item);
            } else if(kinds[i]==BACK) {
                back=i;balance=names[i];item=null;
            } else if(item!=null && !item.locked && kinds[i]==OpenDsOffers.SHOP_BUY) {
                item.buy=i;
            } else if(item!=null && !item.locked && kinds[i]==OpenDsOffers.SHOP_REFUND) {
                item.refund=i;
            } else item=null;
        }
    }
}
