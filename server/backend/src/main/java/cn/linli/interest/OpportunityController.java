package cn.linli.interest;

import cn.linli.auth.AuthenticatedUser;
import cn.linli.workorder.VenueLedger;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class OpportunityController {
    private final OpportunityBoard board;
    private final VenueLedger ledger;

    public OpportunityController(OpportunityBoard board, VenueLedger ledger) {
        this.board = board;
        this.ledger = ledger;
    }

    @GetMapping("/opportunity-board")
    public OpportunityBoard.Board board(@AuthenticationPrincipal AuthenticatedUser user) {
        return board.read(user);
    }

    @GetMapping("/opportunity-board/unread")
    public int unread(@AuthenticationPrincipal AuthenticatedUser user) {
        return board.unread(user.id());
    }

    @PostMapping("/opportunity-board/notices/{id}/read")
    public void read(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
        board.acknowledge(user.id(),id);
    }

    @PostMapping("/opportunity-board/{id}/{action}")
    public void respond(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id,
                        @PathVariable OpportunityBoard.Action action) {
        board.respond(user.id(),id.toString(),action);
    }

    @GetMapping("/venue-uses")
    public List<VenueLedger.Use> uses(@AuthenticationPrincipal AuthenticatedUser user,
                                     @RequestParam(required=false) UUID orderId) {
        return ledger.list(user,orderId==null ? null : orderId.toString());
    }

    @GetMapping("/venue-uses/{kind}/{id}/orders")
    public List<VenueLedger.Report> reports(@AuthenticationPrincipal AuthenticatedUser user,
                                            @PathVariable String kind, @PathVariable UUID id) {
        return ledger.reports(user,kind,id.toString());
    }

    public record Link(String kind, UUID id) {}

    @PostMapping("/venue-uses/orders/{orderId}")
    public void link(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID orderId,
                     @RequestBody Link link) {
        ledger.link(user,orderId.toString(),link.kind(),link.id()==null ? null : link.id().toString());
    }
}
