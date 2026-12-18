package com.fushu.mmceoneblock.proxy;

import com.fushu.mmceoneblock.common.validation.DevHooks;

public class ClientProxy extends CommonProxy {
    @Override
    public void preInit() {
        super.preInit();
        DevHooks.registerClientHarness();
    }
}
