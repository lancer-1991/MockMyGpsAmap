package com.locationlab.fixedpoint;

public final class CoordinateSolverTest {
    static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    interface Task{void run()throws Exception;}
    static void fails(Task task)throws Exception{try{task.run();}catch(Exception expected){return;}throw new AssertionError("Expected failure");}
    public static void main(String[] args)throws Exception{
        MockEngine.Point gps=new MockEngine.Point(30,120,8);
        CoordinateSolver.Projection shifted=p->new MockEngine.Point(p.latitude+0.002,p.longitude+0.006,8);
        CoordinateSolver.Result result=CoordinateSolver.inverse(shifted.forward(gps),shifted);
        require(CoordinateSolver.distanceMeters(gps,result.gps)<0.01,"Fixed coordinate offset is inverted");
        CoordinateSolver.Projection curved=p->new MockEngine.Point(p.latitude+0.002+0.00003*Math.sin(p.longitude),p.longitude+0.006+0.00002*Math.sin(p.latitude),8);
        result=CoordinateSolver.inverse(curved.forward(gps),curved);
        require(CoordinateSolver.distanceMeters(gps,result.gps)<0.1 && result.iterations<=5,"Smooth nonlinear conversion converges");
        result=CoordinateSolver.inverse(gps,p->p);
        require(result.iterations==1 && result.residualMeters==0,"Identity conversions preserve coordinates");
        fails(()->CoordinateSolver.inverse(gps,p->null));
        fails(()->CoordinateSolver.inverse(gps,p->new MockEngine.Point(31,121,8)));
        System.out.println("PASS: 5 coordinate inversion and failure scenarios");
    }
}
