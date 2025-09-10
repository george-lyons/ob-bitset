package com.lyons.orderbook.bitset;

import org.agrona.collections.Int2ObjectHashMap;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Deque;

public class OrderBook {
    private final BitSet bidSet;
    private final BitSet offerSet;
    private final Level[] bids;
    private final Level[] offers;
    public PriceIdxMapper priceIdxMapper;
    private final Int2ObjectHashMap<Order> orderIdLookup = new Int2ObjectHashMap<>();
    private final int bestBidIdx = Integer.MAX_VALUE; //bitwise -
    private final int bestOfferIdx = 0; //bitwise

    public OrderBook(PriceIdxMapper priceIdxMapper) {
        this.priceIdxMapper = priceIdxMapper;
        this.bidSet = new BitSet(priceIdxMapper.levels);
        this.offerSet = new BitSet(priceIdxMapper.levels);
        this.bids = new Level[priceIdxMapper.levels];
        this.offers = new Level[priceIdxMapper.levels];

        for (int i = 0; i < priceIdxMapper.levels; i++) {
            bids[i] = new Level(priceIdxMapper.getPx(i));
            offers[i] = new Level(priceIdxMapper.getPx(i));
        }
    }

    public Level getBestBid() {
        return bids[bidSet.previousSetBit(bestBidIdx)];
    }

    public Level getBestOffer() {
        return offers[offerSet.nextSetBit(bestOfferIdx)];
    }

    public Level get(Side side, int px) {
        return side == Side.BUY ? bids[priceIdxMapper.getIdx(px)] : offers[priceIdxMapper.getIdx(px)];
    }

    public void newOrder(Order order) {
        assert !orderIdLookup.containsKey(order.orderId);
        orderIdLookup.put(order.orderId, order);

        int idx = priceIdxMapper.getIdx(order.price);
        if (order.side == Side.BUY) {
            bids[idx].addOrder(order);
            bidSet.set(idx); //make live bit
        } else {
            offers[idx].addOrder(order);
            offerSet.set(idx); // make live bit
        }
    }

    public boolean cancelOrder(int id) {
        //get order from map - by id
        Order order = orderIdLookup.remove(id);
        if (order == null) {
            return false;
        }
        order.setCancelled();
        return true;
    }

    public boolean modifyOrder(OrderBook.Order newOrder, int prevId) {
        OrderBook.Order prevOrder = orderIdLookup.get(prevId);
        if (prevOrder == null) {
            return false;
        }
        assert newOrder.price == prevOrder.price;
        cancelOrder(prevOrder.orderId);
        newOrder(newOrder);
        return true;
    }

    /**
     * 	•	bestBidIndex >= 0 → means there’s at least one non-empty bid level. (previousSetBit returns -1 if none).
     * 	•	bestOfferIndex >= 0 → means there’s at least one non-empty ask level. (nextSetBit returns -1 if none).
     * 	•	bestBidIndex >= bestOfferIndex → means the highest bid price ≥ lowest ask price. In other words, buyers are willing to pay at least what sellers are asking → the book is crossed, so a trade can happen.
     */
    public void match() {
        int bestBidIndex = bidSet.previousSetBit(bidSet.length()); // highest non-empty bid level
        int bestOfferIndex = offerSet.nextSetBit(0); // lowest  non-empty ask levelO

        //1) start where bid > ask - on indexes
        //2) anything here is a fill!!!!
        //3) but we need to ignore when empty and go to next bit
        //4) poll next live order for each one
        //5) math.max (A,B) qty is fill
        //6) minus qtys eacg
        //7) create trades
        //8) check if gone to 0, then need to go next bit, else stay

        while (bestBidIndex >= 0 && bestOfferIndex >= 0 && bestBidIndex >= bestOfferIndex) {
            Level B = bids[bestBidIndex];
            Level A = offers[bestOfferIndex];
            Order bid = B.pollLive();
            Order ask = A.pollLive();

            if (bid == null) {
                bidSet.clear(bestBidIndex);
                bestBidIndex = bidSet.previousSetBit(bestBidIndex - 1);
                continue;
            }

            if (ask == null) {
                offerSet.clear(bestOfferIndex);
                bestOfferIndex = offerSet.nextSetBit(bestOfferIndex + 1);
                continue;
            }

            //anything is a fill
            int traded = Math.min(bid.quantity, ask.quantity);
            bid.quantity = bid.quantity - traded;
            ask.quantity = ask.quantity - traded;

            System.out.println("Fill at " + traded + " amt, for bid_price: " + bid.price + " ask_price: " + ask.price);


            if (bid.quantity == 0) B.ordersAtLevel.pollFirst();   // maintain FIFO at the level
            if (ask.quantity == 0) A.ordersAtLevel.pollFirst();


            if (B.totalQty() == 0) {
                bidSet.clear(bestBidIndex);
                bestBidIndex = bidSet.previousSetBit(bestBidIndex - 1);
            }
            if (A.totalQty() == 0) {
                offerSet.clear(bestOfferIndex);
                bestOfferIndex = offerSet.nextSetBit(bestOfferIndex + 1);
            }
        }
    }

    public void appendTo(StringBuilder sb) {
        //best bid is highest
        final int px_bid_best = priceIdxMapper.getPx(bidSet.previousSetBit(Integer.MAX_VALUE)); //highest is best
        final int px_bid_worst = priceIdxMapper.getPx(offerSet.nextSetBit(0)); //lowest is best

        System.out.println(px_bid_best);
        System.out.println(px_bid_worst);
    }

    public record PriceIdxMapper(int base, int levels, int tick) {
        public int getIdx(int price) {
            //base = 1000, levels = 2000
            //idx 0 = 1000, idx 1999 = 3000
            //px = 2000 - idx should be 1000
            final int d = (price - base);
            assert ((d % tick) == 0 && (d >= -1) && (d <= levels));
            //d = 50
            final int i = d / tick;
            assert (i >= 0) && (i <= levels - 1);
            return i;
        }

        public int getPx(int index) {
            //0 --> base
            assert index >= 0 && index < levels;
            int price = base + index;
            return price;
        }
    }

    //todo - optimize - ring buffer - use agrona
    //buffer - order at each node
    public static class Level {
        public Deque<Order> ordersAtLevel = new ArrayDeque<>();

        public final int px;

        public Level(int px) {
            this.px = px;
        }

        //on match remove any cancelled order - very smart and simple
        public OrderBook.Order pollLive() {
            //poll through to FIRST live order
            while (!ordersAtLevel.isEmpty() && (ordersAtLevel.peek().quantity == 0)) {
                ordersAtLevel.poll();
            }
            return ordersAtLevel.peek();
        }

        public void addOrder(Order order) {
            assert order.price == px;
            ordersAtLevel.add(order);
        }

        //not effficient - for test purpose
        public long totalQty() {
            return ordersAtLevel.stream().mapToInt(o -> o.quantity).sum();
        }

        public void append(StringBuilder appendable) {
            //we can update
            long totalQty = ordersAtLevel.stream().mapToInt(o -> o.quantity).sum();
            appendable.append("px: ").append(px).append("qty: ").append(totalQty);
        }
    }


    public static class Order {
        public final int orderId;
        private int quantity;
        private final Side side;
        private final int price;

        public Order(int orderId, int quantity, Side side, int price) {
            this.orderId = orderId;
            this.quantity = quantity;
            this.side = side;
            this.price = price;
        }

        public boolean isLive() {
            return quantity > 0;
        }

        public void setCancelled() {
            quantity = 0;
        }
    }


    public enum Side {
        BUY,
        SELL
    }


}
