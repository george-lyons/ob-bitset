package com.lyons.orderbook.bit;

import java.util.BitSet;

/**
 * Explains for the purpose of OB
 *
 * I have incoming px
 * do px -> index lookup
 * in bids/offers - add there
 * have an order Id to Order lookup
 */
public class BitSetClass {
    private static BitSet set = new BitSet(100);

    public static void main(String[] args) {
        set.set(1);
        set.set(55);
        set.set(85);

        System.out.println(set.get(0));
        System.out.println(set.get(1));
        System.out.println(set.get(55));
        System.out.println(set.get(60));

        System.out.println(set.nextSetBit(0));
        System.out.println(set.nextSetBit(2));
        System.out.println(set.nextSetBit(56));

        System.out.println(set.previousSetBit(Integer.MAX_VALUE));
    }
}
