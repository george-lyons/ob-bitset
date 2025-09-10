package com.lyons.orderbook.bitset;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;


class OrderBookTest {
    OrderBook orderBook;

    @BeforeEach
    void setUp() {
        final OrderBook.PriceIdxMapper priceIdxMapper = new OrderBook.PriceIdxMapper(2000, 2000, 1);
        orderBook = new OrderBook(priceIdxMapper);
    }

    private void setOrderBook() {
        orderBook.newOrder(order(1, 100, OrderBook.Side.BUY, 3001));
        orderBook.newOrder(order(2, 100, OrderBook.Side.BUY, 3002));
        orderBook.newOrder(order(3, 100, OrderBook.Side.BUY, 3003));
        orderBook.newOrder(order(4, 100, OrderBook.Side.BUY, 3001));

        orderBook.newOrder(order(5, 100, OrderBook.Side.SELL, 3004));
        orderBook.newOrder(order(6, 100, OrderBook.Side.SELL, 3005));
        orderBook.newOrder(order(7, 100, OrderBook.Side.SELL, 3006));
        orderBook.newOrder(order(8, 100, OrderBook.Side.SELL, 3006));
    }

    @Test
    void order_book_set_and_best_bid_offer() {
        setOrderBook();
        assertEquals(100, orderBook.getBestBid().totalQty());
        assertEquals(3003, orderBook.getBestBid().px);

        assertEquals(100, orderBook.getBestOffer().totalQty());
        assertEquals(3004, orderBook.getBestOffer().px);
    }

    @Test
    void order_book_set_and_validate_levels() {
        setOrderBook();
        assertEquals(200, orderBook.get(OrderBook.Side.BUY, 3001).totalQty());
        assertEquals(100, orderBook.get(OrderBook.Side.BUY, 3002).totalQty());
        assertEquals(200, orderBook.get(OrderBook.Side.SELL, 3006).totalQty());
        assertEquals(100, orderBook.get(OrderBook.Side.SELL, 3005).totalQty());
    }

    @Test
    void order_book_set_assert_best_bid() {
        setOrderBook();
        assertEquals(3003, orderBook.getBestBid().px);
    }

    @Test
    void order_book_set_assert_best_offer() {
        setOrderBook();
        assertEquals(3004, orderBook.getBestOffer().px);
    }

    @Test
    void order_book_set_and_cancel_buy() {
        setOrderBook();
        orderBook.cancelOrder(4);
        assertEquals(100, orderBook.get(OrderBook.Side.BUY, 3001).totalQty());
    }

    @Test
    void order_book_set_and_cancel_sell() {
        setOrderBook();
        orderBook.cancelOrder(5);
        assertEquals(0, orderBook.get(OrderBook.Side.SELL, 3004).totalQty()); //zero - match will remove
    }

    @Test
    void order_book_set_and_cancel_buy_modify() {
        setOrderBook();
        orderBook.modifyOrder(order(9, 300, OrderBook.Side.SELL, 3005), 6);
        assertEquals(300, orderBook.get(OrderBook.Side.SELL, 3005).totalQty());
    }

    @Test
    void assert_bitwise_highes_bid() {
        setOrderBook();
        orderBook.appendTo(new StringBuilder());
    }

    @Test
    void order_book_set_and_match_across_eac() {
        orderBook.newOrder(order(1, 100, OrderBook.Side.BUY, 3001));
        orderBook.newOrder(order(2, 100, OrderBook.Side.BUY, 3002));
        orderBook.newOrder(order(3, 100, OrderBook.Side.BUY, 3003));
        orderBook.newOrder(order(4, 100, OrderBook.Side.BUY, 3001));

        orderBook.newOrder(order(5, 100, OrderBook.Side.SELL, 3004));
        orderBook.newOrder(order(6, 100, OrderBook.Side.SELL, 3005));
        orderBook.newOrder(order(7, 100, OrderBook.Side.SELL, 3006));
        orderBook.newOrder(order(8, 100, OrderBook.Side.SELL, 3006));

        orderBook.match();
    }


    @Test
    void order_book_set_and_match() {
        setMatchingOrderBook();
        orderBook.match();
        assertEquals(0, orderBook.get(OrderBook.Side.BUY, 3005).totalQty());
        assertEquals(100, orderBook.get(OrderBook.Side.SELL, 3005).totalQty());
        assertEquals(100, orderBook.get(OrderBook.Side.BUY, 3004).totalQty());
        assertEquals(0, orderBook.get(OrderBook.Side.SELL, 3004).totalQty());

        assertEquals(3004 , orderBook.getBestBid().px);
        assertEquals(3005 , orderBook.getBestOffer().px);
    }

    private void setMatchingOrderBook() {
        orderBook.newOrder(order(1, 100, OrderBook.Side.BUY, 3001));
        orderBook.newOrder(order(2, 100, OrderBook.Side.BUY, 3002));
        orderBook.newOrder(order(3, 100, OrderBook.Side.BUY, 3003));
        orderBook.newOrder(order(4, 100, OrderBook.Side.BUY, 3001));

        orderBook.newOrder(order(5, 100, OrderBook.Side.SELL, 3004));
        orderBook.newOrder(order(6, 100, OrderBook.Side.SELL, 3005));
        orderBook.newOrder(order(7, 100, OrderBook.Side.SELL, 3006));
        orderBook.newOrder(order(8, 100, OrderBook.Side.SELL, 3006));

        //match TOB - price/time priorit
        orderBook.newOrder(order(9, 100, OrderBook.Side.BUY, 3004));
        orderBook.newOrder(order(10, 100, OrderBook.Side.BUY, 3005)); //3005 gets filled first - WITH 3004 (best px), so 3005 SELL still there
    }

    @Test
    void map_px() {
        assertEquals(50, orderBook.priceIdxMapper.getIdx(2050));
    }

    @Test
    void map_idx() {
        assertEquals(2050, orderBook.priceIdxMapper.getPx(50));
    }

    @Test
    void orders_at_level_first_live() {
        OrderBook.Order one = order(1, 100, OrderBook.Side.BUY, 100);
        OrderBook.Order two = order(2, 100, OrderBook.Side.BUY, 100);
        OrderBook.Order three = order(3, 100, OrderBook.Side.BUY, 100);
        OrderBook.Order four = order(4, 100, OrderBook.Side.BUY, 100);
        OrderBook.Level level = new OrderBook.Level(100);
        level.addOrder(one);
        level.addOrder(two);
        level.addOrder(three);
        level.addOrder(four);
        one.setCancelled();
        assertEquals(2, level.pollLive().orderId);
    }

    @Test
    void twoFills_in_one_match_call() {
        // base 3000, tick 1, enough levels
        var ob = new OrderBook(new OrderBook.PriceIdxMapper(3000, 1000, 1));

        // Two asks @3004 (FIFO), two bids @3005 → still crossed after first fill
        ob.newOrder(order(1, 100, OrderBook.Side.SELL, 3004));
        ob.newOrder(order(2, 100, OrderBook.Side.SELL, 3004));
        ob.newOrder(order(3, 100, OrderBook.Side.BUY,  3005));
        ob.newOrder(order(4, 100, OrderBook.Side.BUY,  3005));

        ob.match(); // should execute TWO trades: (3 vs 1) and (4 vs 2)

        assertEquals(0, ob.get(OrderBook.Side.SELL, 3004).totalQty(), "all asks @3004 filled");
        assertEquals(0, ob.get(OrderBook.Side.BUY,  3005).totalQty(), "all bids @3005 filled");
    }

    static OrderBook.Order order(int orderId, int quantity, OrderBook.Side side, int price) {
        return new OrderBook.Order(orderId, quantity, side, price);
    }

    @AfterEach
    void tearDown() {
    }
}