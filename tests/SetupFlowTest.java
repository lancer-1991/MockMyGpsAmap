import com.github.warren_bank.mock_location.ui.setup.SetupFlow;
import com.github.warren_bank.mock_location.ui.setup.SetupFlow.Snapshot;
import com.github.warren_bank.mock_location.ui.setup.SetupFlow.Step;

public final class SetupFlowTest {
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
    public static void main(String[] args) {
        Snapshot ready=new Snapshot(true,true,true,false,false);
        check(ready.ready(),"Fixed positioning must not require optional overlay permission");
        check(new Snapshot(false,false,false,true,false).next()==Step.MOCK_APP,"Guide must first identify missing mock selection");
        check(new Snapshot(true,false,false,true,false).next()==Step.PRECISE_LOCATION,"Approximate-only grant is insufficient for this mode");
        check(new Snapshot(true,true,false,false,false).next()==Step.LOCATION_SWITCH,"Disabled system location must be reported");
        Snapshot needsOverlay=new Snapshot(true,true,true,true,false);
        check(needsOverlay.next()==Step.OVERLAY,"Enabled joystick needs explicit overlay authorization");
        SetupFlow flow=new SetupFlow();
        check(!flow.finishSetup(true,ready),"Opening settings alone must never start location");
        check(!flow.requestStart(needsOverlay),"Start must wait for missing authorization");
        check(!flow.finishSetup(false,ready),"Backing out of setup must cancel pending start");
        check(!flow.finishSetup(true,ready),"A later unrelated permission grant must not restart cancelled work");
        flow.requestStart(needsOverlay);
        check(flow.finishSetup(true,ready),"Explicit completion can continue the original start request");
        check(!flow.finishSetup(true,ready),"Completion callback must be consumed only once");
        flow.requestStart(needsOverlay);
        check(!flow.finishSetup(true,needsOverlay),"Revoked permission at return must block start");
        flow.requestStart(needsOverlay);
        flow.cancel();
        check(!flow.isStartPending(),"User cancellation must clear intent");
        check(!new SetupFlow().finishSetup(true,ready),"Process recreation must not invent a pending start");
        check(new SetupFlow().requestStart(ready),"Configured daily use must start on one explicit request");
        System.out.println("PASS: 15 setup sequencing, optional permission, cancellation and start authorization checks");
    }
}
