/** A capability an app can check with `host.has()`. docs/specs/sdk-api.md#capabilities */
                        
             
            
              
                    
                
             
                
                
                     
           

                           
                     
                         
                        
                      
                    
                 
                 

                       
                                                                                

/** Rejection reason of every `host.*` promise. */
export class HostError extends Error {
           code               ;

  constructor(code               , message        ) {
    super(message);
    this.name = 'HostError';
    this.code = code;
  }
}

                          
             
                  
               
 

                               
                
                
               
 

                           
                                                                         
             
                                                   
                      
                
                
                              
 

                                
             
                                            
             
                  
                
                
 

/** Key-value storage shared by the app and its background tasks. */
                              
                                                        
                                                    
                                     
                                           
 

                                                           

                                  
                                                                                                    
              
                                                                                         
                          
                                
                          
 

                             
                                                   
                      
                      
 

/** Sign-in through the system browser. docs/specs/sdk-api.md#sign-in */
                           
                                                      
 

/** Lifecycle events: the app came to the front (`resume`) or left it (`pause`). */
                                           

/** The `host` object. docs/specs/sdk-api.md#api */
                       
                              
                                                      
                        
                                       
                                                                           
                                                         
                                
                          
                                                    
                                                                    
                                                            
                                    
                                        
 

/** The `ctx` a background task receives. docs/specs/sdk-api.md#background-tasks */
                              
                          
                                        
                       
                                                                
                            
                                                              
                                
                                                                                                                             
                                                    
                                                                                                         
                                                                  
 

                                
                                                                
                                   
                                                  
                
 

                               
                       
                          
                                 
                                                     
                          
                                  
 

/** The default export of a task script. */
                                                                      
