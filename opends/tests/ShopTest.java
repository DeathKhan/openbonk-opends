// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

public final class ShopTest {
    private static void check(boolean value) { if(!value)throw new AssertionError(); }
    public static void main(String[] args) {
        int entry=OpenDsShop.ENTRY,buy=OpenDsOffers.SHOP_BUY,refund=OpenDsOffers.SHOP_REFUND,back=OpenDsShop.BACK;
        int[] kinds={buy,entry,buy,refund,entry,entry,buy,entry,refund,back,buy};
        String[] labels={"10","Silver\topen\t1 / 5\tMore silver\t8","8","5",
                "Skip\topen\t0 / 2\tAnother skip\t24","??\tlocked\t0 / 3\tSECRET\t10","10",
                "bad row","3","20","5"};
        OpenDsShop shop=new OpenDsShop(kinds,labels);
        check(shop.items.size()==3 && shop.back==9 && shop.balance.equals("20"));
        OpenDsShop.Item silver=shop.items.get(0),skip=shop.items.get(1),hidden=shop.items.get(2);
        check(silver.index==1 && silver.buy==2 && silver.refund==3 && silver.level.equals("1 / 5"));
        check(skip.buy==-1 && skip.refund==-1 && skip.price.equals("24"));
        check(hidden.locked && hidden.description.isEmpty() && hidden.level.isEmpty() && hidden.price.isEmpty());
        check(hidden.buy==-1 && hidden.refund==-1);
        OpenDsOffers.Confirmation confirm=new OpenDsOffers.Confirmation();
        check(OpenDsOffers.enabled(OpenDsShop.BACK) && confirm.submit(OpenDsShop.BACK,79));
        check(OpenDsOffers.enabled(OpenDsShop.OPEN));
        check(!confirm.submit(buy,81) && !confirm.submit(buy,82) && confirm.submit(buy,82));
        check(!confirm.submit(refund,83) && confirm.cancel() && !confirm.submit(refund,83));
        System.out.println("Shop products, wallet, hidden requirements and transaction confirmation passed");
    }
}
