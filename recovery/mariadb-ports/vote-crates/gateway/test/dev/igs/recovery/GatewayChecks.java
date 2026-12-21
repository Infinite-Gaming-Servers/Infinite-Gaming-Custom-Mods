package dev.igs.recovery;

import com.vexsoftware.votifier.model.Vote;
import com.vexsoftware.votifier.support.forwarding.proxy.client.VotifierProtocol2Encoder;
import com.vexsoftware.votifier.support.forwarding.proxy.client.VotifierProtocol2HandshakeHandler;
import com.vexsoftware.votifier.support.forwarding.proxy.client.VotifierResponseHandler;
import com.vexsoftware.votifier.util.KeyCreator;
import com.vexsoftware.votifier.util.standalone.VotifierServerBuilder;
import com.vexsoftware.votifier.util.standalone.VoteReceiver;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.Delimiters;
import io.netty.handler.codec.string.StringDecoder;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** End-to-end socket fixture using the exact upstream NuVotifier client handlers. */
public final class GatewayChecks {
    private static final InetSocketAddress UNUSED = new InetSocketAddress("127.0.0.1",0);
    private static final UUID PLAYER = UUID.fromString("c74d521e-0d08-450c-a07b-061e5f2463a8");
    private static int passed;

    private static boolean send(NioEventLoopGroup loop, int port, Vote vote, String token) throws Exception {
        var done = new CompletableFuture<Boolean>();
        var receiver = new VotifierServerBuilder().bind(UNUSED).receiver(new VoteReceiver() {
            @Override public void onVote(Vote v) {}
            @Override public void onException(Throwable t) {}
        }).create();
        var connection = new Bootstrap().group(loop).channel(NioSocketChannel.class)
            .handler(new ChannelInitializer<SocketChannel>() {
                @Override public void initChannel(SocketChannel channel) {
                    channel.pipeline().addLast(new DelimiterBasedFrameDecoder(4096,true,Delimiters.lineDelimiter()));
                    channel.pipeline().addLast(new StringDecoder(StandardCharsets.US_ASCII));
                    channel.pipeline().addLast(new VotifierProtocol2Encoder(KeyCreator.createKeyFrom(token)));
                    channel.pipeline().addLast(new VotifierProtocol2HandshakeHandler(vote,new VotifierResponseHandler() {
                        @Override public void onSuccess() { done.complete(true); }
                        @Override public void onFailure(Throwable e) { done.complete(false); }
                    },receiver));
                }
            }).connect("127.0.0.1",port).sync();
        try {
            return done.get(7,TimeUnit.SECONDS);
        } finally {
            connection.channel().close().sync();
        }
    }

    public static void main(String[] args) throws Exception {
        String providerToken = System.getenv("FIX_TOKEN");
        String otherToken = System.getenv("FIX_OTHER_TOKEN");
        int port = Integer.parseInt(args[1]);
        String endpoint = "localhost:"+args[0]+"/";
        var vs = Maria.verifiedTls(endpoint+"votes_prod","fixture_votes",System.getenv("FIX_VOTES"),args[2]);
        var ks = Maria.verifiedTls(endpoint+"keys_prod","fixture_keys",System.getenv("FIX_KEYS"),args[2]);
        var admin = Maria.verifiedTls(endpoint+"votes_prod","fixture_admin",System.getenv("FIX_ADMIN"),args[2]);
        var ledger = new VoteLedger(vs,"igs");
        var keys = new CrateStore(ks,"target");
        long initial = LiveChecks.number(vs,"SELECT COUNT(*) FROM vote_delivery");
        long seconds = System.currentTimeMillis()/1000L;
        var loop = new NioEventLoopGroup(1);
        try {
            var event = new Vote("site","NetPlayer","192.0.2.10",String.valueOf(seconds));
            check("official V2 sender received acknowledgment",send(loop,port,event,providerToken));
            check("acknowledged input is already committed",LiveChecks.number(vs,"SELECT COUNT(*) FROM vote_delivery")==initial+1);
            check("case and seconds/milliseconds replay accepted",send(loop,port,new Vote("site","NETPLAYER","192.0.2.11",Long.toString(seconds*1000L)),providerToken));
            check("normalized replay leaves one vote",LiveChecks.number(vs,"SELECT COUNT(*) FROM vote_delivery")==initial+1);
            check("wrong token is not accepted",!send(loop,port,new Vote("site","NetPlayer","192.0.2.12",Long.toString(seconds+1)),otherToken));
            check("unknown provider is not accepted",!send(loop,port,new Vote("other","NetPlayer","192.0.2.12",Long.toString(seconds+1)),providerToken));
            check("unmapped username acknowledged only as failure",!send(loop,port,new Vote("site","NoMapping","192.0.2.12",Long.toString(seconds+1)),providerToken));
            check("future timestamp refused",!send(loop,port,new Vote("site","NetPlayer","192.0.2.12",Long.toString(seconds+1000)),providerToken));
            check("no credit to wrong world",ledger.lease(PLAYER,"wrong",30).isEmpty());
            long before = LiveChecks.number(ks,"SELECT SUM(quantity) FROM virtual_key_balance");
            var worker = new DeliveryWorker(ledger,keys,"target");
            check("real ingress reaches the one-time reward worker",worker.deliverOne(PLAYER,30)==DeliveryWorker.Result.DELIVERED
                    && LiveChecks.number(ks,"SELECT SUM(quantity) FROM virtual_key_balance")==before+2);
            check("worker repeat adds no credit",worker.deliverOne(PLAYER,30)==DeliveryWorker.Result.EMPTY
                    && LiveChecks.number(ks,"SELECT SUM(quantity) FROM virtual_key_balance")==before+2);
            try (var c = admin.getConnection(); var s = c.createStatement()) {
                s.executeUpdate("SET GLOBAL innodb_flush_log_at_trx_commit=2");
                try {
                    check("undurable writes never receive a success response",
                        !send(loop,port,new Vote("site","NetPlayer","192.0.2.12",Long.toString(seconds+2)),providerToken));
                } finally {
                    s.executeUpdate("SET GLOBAL innodb_flush_log_at_trx_commit=1");
                }
            }
            check("rejected votes were not retained",LiveChecks.number(vs,"SELECT COUNT(*) FROM vote_delivery")==initial+1);
        } finally {
            loop.shutdownGracefully(0,5,TimeUnit.SECONDS).sync();
        }
        System.out.println(passed+" live gateway checks passed");
    }
    private static void check(String label, boolean result) {
        if (!result) throw new AssertionError(label);
        System.out.println("PASS G"+(++passed)+" "+label);
    }
}
